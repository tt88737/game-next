package com.gamenext.common.lock;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 集群兼容分布式锁助手（零 Redis 直接依赖）：
 * - 若容器存在 {@link DistributedLockBackend}（如生产环境自动装配的 Redis 后端），优先走集群分布式锁；
 * - 无后端或后端连接异常（如本地单测 H2 环境）时优雅降级为 64 槽本地分段锁；
 * - 成功获取分布式锁后，业务代码抛出的任何异常均原样抛出并正常释放锁，绝不误判为故障重试。
 */
@Slf4j
@Component
public class DistributedLockHelper {

    public static final String LOCK_KEY_PREFIX = "gn:lock:";
    private static final long RETRY_INTERVAL_MS = 30L;
    private static final int LOCAL_LOCK_STRIPES = 64;

    private final ObjectProvider<DistributedLockBackend> backendProvider;
    private final ReentrantLock[] localLocks = initLocalLocks(LOCAL_LOCK_STRIPES);

    public DistributedLockHelper(ObjectProvider<DistributedLockBackend> backendProvider) {
        this.backendProvider = backendProvider;
    }

    private static ReentrantLock[] initLocalLocks(int size) {
        ReentrantLock[] locks = new ReentrantLock[size];
        for (int i = 0; i < size; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

    /**
     * 阻塞重试获取分布式锁并执行临界区逻辑。
     */
    public <T> T executeWithLock(String lockKey, long ttlMs, long waitTimeoutMs, Supplier<T> action) {
        validateTtl(ttlMs);
        String safeKey = normalizeKey(lockKey);
        long safeWaitMs = Math.max(0L, waitTimeoutMs);

        DistributedLockBackend backend = resolveAvailableBackend();
        if (backend != null) {
            String fullKey = LOCK_KEY_PREFIX + safeKey;
            String token = UUID.randomUUID().toString();
            long deadlineMs = System.currentTimeMillis() + safeWaitMs;
            boolean acquired = false;
            boolean backendUnavailable = false;

            while (true) {
                try {
                    if (backend.tryAcquire(fullKey, token, ttlMs)) {
                        acquired = true;
                        break;
                    }
                } catch (Exception ex) {
                    log.warn("分布式锁加锁失败，优雅降级为本地分段锁: key={}, err={}", safeKey, ex.getMessage());
                    backendUnavailable = true;
                    break;
                }

                if (System.currentTimeMillis() >= deadlineMs) {
                    throw new BizException(ErrorCode.BIZ_ERROR, "系统繁忙，请稍后重试");
                }
                sleepBeforeRetry();
            }

            if (acquired) {
                try {
                    return action.get();
                } finally {
                    safeRelease(backend, fullKey, token);
                }
            }
            if (!backendUnavailable) {
                throw new BizException(ErrorCode.BIZ_ERROR, "系统繁忙，请稍后重试");
            }
        }

        return executeWithLocalLock(safeKey, safeWaitMs, action);
    }

    /**
     * 非阻塞尝试获取分布式锁（用于多节点定时任务去重）；未获取到锁直接跳过并返回 {@code false}。
     */
    public boolean tryExecuteWithLock(String lockKey, long ttlMs, Runnable action) {
        return tryExecuteWithLock(lockKey, ttlMs, 0L, action);
    }

    /**
     * 非阻塞尝试获取分布式锁并支持最短持有时间保护（防集群节点 NTP 时钟偏移重复跑同一分钟任务）。
     *
     * @param lockKey       业务锁键
     * @param ttlMs         锁最大存活时间（毫秒，必须 > 0）
     * @param lockAtLeastMs 最短持有时间（毫秒）；执行耗时不足时通过原子收敛 TTL 保留至到期
     * @param action        临界区任务
     * @return {@code true} 成功拿到锁并执行；{@code false} 未拿到锁已跳过
     */
    public boolean tryExecuteWithLock(String lockKey, long ttlMs, long lockAtLeastMs, Runnable action) {
        validateTtl(ttlMs);
        String safeKey = normalizeKey(lockKey);
        long safeAtLeastMs = Math.max(0L, Math.min(lockAtLeastMs, ttlMs));

        DistributedLockBackend backend = resolveAvailableBackend();
        if (backend != null) {
            String fullKey = LOCK_KEY_PREFIX + safeKey;
            String token = UUID.randomUUID().toString();
            boolean acquired;
            try {
                acquired = backend.tryAcquire(fullKey, token, ttlMs);
            } catch (Exception ex) {
                log.warn("定时任务分布式锁加锁失败，优雅降级为本地分段锁: key={}, err={}", safeKey, ex.getMessage());
                return tryExecuteWithLocalLock(safeKey, action);
            }

            if (!acquired) {
                return false;
            }
            long lockedAt = System.currentTimeMillis();
            try {
                action.run();
                return true;
            } finally {
                long elapsed = System.currentTimeMillis() - lockedAt;
                if (safeAtLeastMs <= 0L || elapsed >= safeAtLeastMs) {
                    safeRelease(backend, fullKey, token);
                } else {
                    safeShortenExpiry(backend, fullKey, token, safeAtLeastMs - elapsed);
                }
            }
        }

        return tryExecuteWithLocalLock(safeKey, action);
    }

    private <T> T executeWithLocalLock(String lockKey, long waitTimeoutMs, Supplier<T> action) {
        ReentrantLock localLock = getLocalLock(lockKey);
        boolean acquired;
        try {
            acquired = localLock.tryLock(waitTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.BIZ_ERROR, "系统繁忙，请稍后重试");
        }
        if (!acquired) {
            throw new BizException(ErrorCode.BIZ_ERROR, "系统繁忙，请稍后重试");
        }
        try {
            return action.get();
        } finally {
            localLock.unlock();
        }
    }

    private boolean tryExecuteWithLocalLock(String lockKey, Runnable action) {
        ReentrantLock localLock = getLocalLock(lockKey);
        if (!localLock.tryLock()) {
            return false;
        }
        try {
            action.run();
            return true;
        } finally {
            localLock.unlock();
        }
    }

    private void safeRelease(DistributedLockBackend backend, String fullKey, String token) {
        try {
            backend.release(fullKey, token);
        } catch (Exception ex) {
            log.warn("分布式锁解锁异常（将等待 TTL 自动过期）: key={}, err={}", fullKey, ex.getMessage());
        }
    }

    private void safeShortenExpiry(DistributedLockBackend backend, String fullKey, String token, long remainingMs) {
        try {
            backend.shortenExpiry(fullKey, token, Math.max(1L, remainingMs));
        } catch (Exception ex) {
            log.warn("分布式锁最短持有期收敛异常（将等待 TTL 自动过期）: key={}, err={}", fullKey, ex.getMessage());
        }
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(RETRY_INTERVAL_MS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.BIZ_ERROR, "系统繁忙，请稍后重试");
        }
    }

    private DistributedLockBackend resolveAvailableBackend() {
        if (backendProvider == null) {
            return null;
        }
        DistributedLockBackend backend = backendProvider.getIfAvailable();
        return (backend != null && backend.isAvailable()) ? backend : null;
    }

    private void validateTtl(long ttlMs) {
        if (ttlMs <= 0L) {
            throw new IllegalArgumentException("ttlMs 必须大于 0");
        }
    }

    private ReentrantLock getLocalLock(String lockKey) {
        return localLocks[Math.floorMod(lockKey.hashCode(), LOCAL_LOCK_STRIPES)];
    }

    private String normalizeKey(String lockKey) {
        return (lockKey == null || lockKey.isBlank()) ? "default" : lockKey.trim();
    }
}
