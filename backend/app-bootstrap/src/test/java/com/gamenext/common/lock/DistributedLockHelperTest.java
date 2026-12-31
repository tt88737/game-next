package com.gamenext.common.lock;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DistributedLockHelperTest {

    @SuppressWarnings("unchecked")
    private ObjectProvider<DistributedLockBackend> providerOf(DistributedLockBackend backend) {
        ObjectProvider<DistributedLockBackend> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(backend);
        return provider;
    }

    private DistributedLockBackend availableBackend() {
        DistributedLockBackend backend = mock(DistributedLockBackend.class);
        when(backend.isAvailable()).thenReturn(true);
        return backend;
    }

    @Test
    void shouldAcquireAndReleaseWithSameToken() {
        DistributedLockBackend backend = availableBackend();
        when(backend.tryAcquire(eq("gn:lock:act:install_ip:1.2.3.4"), anyString(), eq(15_000L)))
                .thenReturn(true);

        DistributedLockHelper helper = new DistributedLockHelper(providerOf(backend));
        String result = helper.executeWithLock("act:install_ip:1.2.3.4", 15_000L, 3_000L, () -> "ok");

        assertEquals("ok", result);
        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(backend, times(1)).tryAcquire(eq("gn:lock:act:install_ip:1.2.3.4"), tokenCaptor.capture(), eq(15_000L));
        assertNotNull(tokenCaptor.getValue());
        assertFalse(tokenCaptor.getValue().isBlank());
        verify(backend, times(1)).release("gn:lock:act:install_ip:1.2.3.4", tokenCaptor.getValue());
        verify(backend, never()).shortenExpiry(anyString(), anyString(), anyLong());
    }

    @Test
    void shouldNotRetryOrFallbackWhenBusinessActionThrowsAndStillRelease() {
        DistributedLockBackend backend = availableBackend();
        when(backend.tryAcquire(eq("gn:lock:biz:key"), anyString(), eq(5_000L))).thenReturn(true);

        DistributedLockHelper helper = new DistributedLockHelper(providerOf(backend));
        AtomicInteger calls = new AtomicInteger(0);

        BizException thrown = assertThrows(BizException.class, () ->
                helper.executeWithLock("biz:key", 5_000L, 1_000L, () -> {
                    calls.incrementAndGet();
                    throw new BizException(ErrorCode.PARAM_ERROR, "业务校验失败");
                }));

        assertEquals(ErrorCode.PARAM_ERROR.getCode(), thrown.getCode());
        assertEquals("业务校验失败", thrown.getMessage());
        assertEquals(1, calls.get());
        verify(backend, times(1)).tryAcquire(eq("gn:lock:biz:key"), anyString(), eq(5_000L));
        verify(backend, times(1)).release(eq("gn:lock:biz:key"), anyString());
    }

    @Test
    void shouldTimeoutWithBizErrorWhenLockBusy() {
        DistributedLockBackend backend = availableBackend();
        when(backend.tryAcquire(eq("gn:lock:busy:key"), anyString(), anyLong())).thenReturn(false);

        DistributedLockHelper helper = new DistributedLockHelper(providerOf(backend));
        BizException ex = assertThrows(BizException.class, () ->
                helper.executeWithLock("busy:key", 5_000L, 80L, () -> "never"));

        assertEquals(ErrorCode.BIZ_ERROR.getCode(), ex.getCode());
        assertEquals("系统繁忙，请稍后重试", ex.getMessage());
        verify(backend, never()).release(anyString(), anyString());
    }

    @Test
    void shouldFallbackToLocalLockWhenBackendUnavailable() {
        DistributedLockBackend backend = availableBackend();
        when(backend.tryAcquire(anyString(), anyString(), anyLong()))
                .thenThrow(new RedisConnectionFailureException("Connection refused"));

        DistributedLockHelper helper = new DistributedLockHelper(providerOf(backend));
        Integer val = helper.executeWithLock("fallback:key", 5_000L, 1_000L, () -> 42);

        assertEquals(42, val);
        verify(backend, never()).release(anyString(), anyString());
    }

    @Test
    void shouldSerializeAndSkipWithLocalFallbackWhenBackendMissing() throws Exception {
        DistributedLockHelper helper = new DistributedLockHelper(providerOf(null));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean skippedRan = new AtomicBoolean(false);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<String> holder = pool.submit(() -> helper.executeWithLock("local:key", 5_000L, 2_000L, () -> {
                entered.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "held";
            }));

            entered.await();
            boolean secondAcquired = helper.tryExecuteWithLock("local:key", 5_000L, () -> skippedRan.set(true));
            assertFalse(secondAcquired);
            assertFalse(skippedRan.get());

            release.countDown();
            assertEquals("held", holder.get());

            boolean thirdAcquired = helper.tryExecuteWithLock("local:key", 5_000L, () -> skippedRan.set(true));
            assertTrue(thirdAcquired);
            assertTrue(skippedRan.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void shouldSkipTryExecuteWithLockAndHonorLockAtLeastMs() {
        DistributedLockBackend backend = availableBackend();
        when(backend.tryAcquire(eq("gn:lock:job:pay_channel_health"), anyString(), eq(240_000L)))
                .thenReturn(false, true, true);

        DistributedLockHelper helper = new DistributedLockHelper(providerOf(backend));
        AtomicInteger runs = new AtomicInteger(0);

        // 1. 被占用时直接跳过
        assertFalse(helper.tryExecuteWithLock("job:pay_channel_health", 240_000L, 30_000L, runs::incrementAndGet));
        assertEquals(0, runs.get());

        // 2. 快速完成且设置了 lockAtLeastMs=30_000L -> 收敛 TTL 而非立即删除
        assertTrue(helper.tryExecuteWithLock("job:pay_channel_health", 240_000L, 30_000L, runs::incrementAndGet));
        assertEquals(1, runs.get());
        ArgumentCaptor<Long> remainingCaptor = ArgumentCaptor.forClass(Long.class);
        verify(backend, times(1)).shortenExpiry(eq("gn:lock:job:pay_channel_health"), anyString(), remainingCaptor.capture());
        assertTrue(remainingCaptor.getValue() > 0L && remainingCaptor.getValue() <= 30_000L);
        verify(backend, never()).release(anyString(), anyString());

        // 3. 未设置 lockAtLeastMs -> 立即原子解锁
        assertTrue(helper.tryExecuteWithLock("job:pay_channel_health", 240_000L, 0L, runs::incrementAndGet));
        assertEquals(2, runs.get());
        verify(backend, times(1)).release(eq("gn:lock:job:pay_channel_health"), anyString());
    }

    @Test
    void shouldRejectNonPositiveTtl() {
        DistributedLockHelper helper = new DistributedLockHelper(providerOf(null));
        assertThrows(IllegalArgumentException.class, () -> helper.executeWithLock("k", 0L, 100L, () -> "x"));
        assertThrows(IllegalArgumentException.class, () -> helper.executeWithLock("k", -5L, 100L, () -> "x"));
        assertThrows(IllegalArgumentException.class, () -> helper.tryExecuteWithLock("k", 0L, () -> {}));
        assertThrows(IllegalArgumentException.class, () -> helper.tryExecuteWithLock("k", -1L, 100L, () -> {}));
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisBackendShouldUseAtomicLuaScripts() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent("gn:lock:job:demo", "tok-1", Duration.ofMillis(10_000L)))
                .thenReturn(Boolean.TRUE);
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(1L);

        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(redis);

        RedisDistributedLockBackend backend = new RedisDistributedLockBackend(redisProvider);
        assertTrue(backend.isAvailable());
        assertTrue(backend.tryAcquire("gn:lock:job:demo", "tok-1", 10_000L));

        backend.shortenExpiry("gn:lock:job:demo", "tok-1", 25_000L);
        verify(redis, times(1)).execute(
                any(RedisScript.class),
                eq(List.of("gn:lock:job:demo")),
                eq("tok-1"),
                eq("25000")
        );

        backend.release("gn:lock:job:demo", "tok-1");
        verify(redis, times(1)).execute(
                any(RedisScript.class),
                eq(List.of("gn:lock:job:demo")),
                eq("tok-1")
        );
    }

    @Test
    void redisBackendShouldBeAvailableWhenStringRedisTemplateRegisteredLater() {
        // 先注册组件（模拟 @ComponentScan 早于 RedisAutoConfiguration），再注册延迟配置提供的 StringRedisTemplate
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(RedisDistributedLockBackend.class, DistributedLockHelper.class);
            ctx.register(LateRedisTemplateConfig.class);
            ctx.refresh();

            RedisDistributedLockBackend backend = ctx.getBean(RedisDistributedLockBackend.class);
            assertTrue(backend.isAvailable());
        }

        // 无 StringRedisTemplate 时，后端仍可装配但 isAvailable() == false，helper 自动走本地锁不误判为被占锁
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(RedisDistributedLockBackend.class, DistributedLockHelper.class);
            ctx.refresh();

            RedisDistributedLockBackend backend = ctx.getBean(RedisDistributedLockBackend.class);
            DistributedLockHelper helper = ctx.getBean(DistributedLockHelper.class);
            assertFalse(backend.isAvailable());
            assertEquals("local-ok", helper.executeWithLock("late:missing", 5_000L, 1_000L, () -> "local-ok"));
        }
    }

    @Configuration
    static class LateRedisTemplateConfig {
        @Bean
        StringRedisTemplate stringRedisTemplate() {
            return mock(StringRedisTemplate.class);
        }
    }
}
