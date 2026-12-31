package com.gamenext.common.lock;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;

/**
 * 基于 Redis {@link StringRedisTemplate} 的分布式锁后端实现。
 * 使用 {@link ObjectProvider} 延迟解析 {@link StringRedisTemplate}，避免普通 {@code @Component}
 * 配合 {@code @ConditionalOnBean} 在自动配置加载前被误判为不装配。
 */
@Slf4j
@Component
@ConditionalOnClass(name = "org.springframework.data.redis.core.StringRedisTemplate")
public class RedisDistributedLockBackend implements DistributedLockBackend {

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private static final DefaultRedisScript<Long> PEXPIRE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('pexpire', KEYS[1], tonumber(ARGV[2])) else return 0 end",
            Long.class
    );

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public RedisDistributedLockBackend(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplateProvider = redisTemplateProvider;
    }

    @Override
    public boolean isAvailable() {
        return redisTemplateProvider.getIfAvailable() != null;
    }

    @Override
    public boolean tryAcquire(String fullKey, String token, long ttlMs) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            throw new IllegalStateException("StringRedisTemplate 未装配，无法使用 Redis 分布式锁");
        }
        Boolean ok = redis.opsForValue().setIfAbsent(fullKey, token, Duration.ofMillis(ttlMs));
        return Boolean.TRUE.equals(ok);
    }

    @Override
    public void release(String fullKey, String token) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            log.warn("Redis 分布式锁解锁跳过：StringRedisTemplate 未装配, key={}", fullKey);
            return;
        }
        try {
            redis.execute(UNLOCK_SCRIPT, Collections.singletonList(fullKey), token);
        } catch (Exception ex) {
            log.warn("Redis 分布式锁解锁异常（将等待 TTL 自动过期）: key={}, err={}", fullKey, ex.getMessage());
        }
    }

    @Override
    public void shortenExpiry(String fullKey, String token, long remainingMs) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            log.warn("Redis 分布式锁最短持有期收敛跳过：StringRedisTemplate 未装配, key={}", fullKey);
            return;
        }
        long safeRemainingMs = Math.max(1L, remainingMs);
        try {
            redis.execute(
                    PEXPIRE_SCRIPT,
                    Collections.singletonList(fullKey),
                    token,
                    String.valueOf(safeRemainingMs)
            );
        } catch (Exception ex) {
            log.warn("Redis 分布式锁最短持有期调整异常（将等待 TTL 自动过期）: key={}, err={}", fullKey, ex.getMessage());
        }
    }
}
