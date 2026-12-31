package com.gamenext.common.lock;

/**
 * 分布式锁后端抽象（解耦可选 Redis 依赖，避免无 Redis classpath 时触发类加载异常）。
 */
public interface DistributedLockBackend {

    /**
     * 当前后端是否已就绪可用（例如底层 Redis 客户端 Bean 已完成装配）。
     */
    default boolean isAvailable() {
        return true;
    }

    /**
     * 非阻塞尝试获取锁（对应 Redis SET NX PX）。
     *
     * @param fullKey 完整锁键
     * @param token   唯一持有者标识
     * @param ttlMs   锁最大存活时间（毫秒，必须 > 0）
     * @return {@code true} 获取成功；{@code false} 锁已被占用
     */
    boolean tryAcquire(String fullKey, String token, long ttlMs);

    /**
     * 仅当当前锁值匹配 {@code token} 时原子删除锁。
     */
    void release(String fullKey, String token);

    /**
     * 仅当当前锁值匹配 {@code token} 时原子调整锁的剩余过期时间（毫秒）。
     */
    void shortenExpiry(String fullKey, String token, long remainingMs);
}
