package com.gamenext.member.service;

import com.gamenext.common.api.NotifySendApi;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpService {

    public static final String SCENE_REGISTER = "REGISTER";
    public static final String SCENE_FORGET_PWD = "FORGET_PWD";
    public static final String SCENE_BIND_CONTACT = "BIND_CONTACT";
    public static final String SCENE_BIND_CARD = "BIND_CARD";

    private static final Set<String> PUBLIC_SCENES = Set.of(SCENE_REGISTER, SCENE_FORGET_PWD);
    private static final Set<String> MEMBER_SCENES = Set.of(SCENE_BIND_CONTACT, SCENE_BIND_CARD);

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    private static final Duration COOLDOWN_TTL = Duration.ofSeconds(60);
    private static final Duration LOCK_TTL = Duration.ofMinutes(15);
    private static final Duration IP_WINDOW_TTL = Duration.ofMinutes(1);
    private static final int MAX_VERIFY_FAILS = 5;

    private static final String PREFIX_CODE = "otp:code:";
    private static final String PREFIX_COOLDOWN = "otp:cooldown:";
    private static final String PREFIX_DAILY = "otp:daily:";
    private static final String PREFIX_IP = "otp:ip:";
    private static final String PREFIX_FAIL = "otp:fail:";
    private static final String PREFIX_LOCK = "otp:lock:";

    private final ObjectProvider<StringRedisTemplate> stringRedisTemplateProvider;
    private final NotifySendApi notifySendApi;
    private final Environment environment;

    @Value("${game-next.otp.daily-limit:20}")
    private int dailyLimit = 20;

    @Value("${game-next.otp.ip-limit-per-min:30}")
    private int ipLimitPerMin = 30;

    @Value("${game-next.otp.enforce:#{null}}")
    private Boolean enforceProperty;

    private final ConcurrentHashMap<String, LocalEntry> localStore = new ConcurrentHashMap<>();

    public boolean isOtpEnforced() {
        if (enforceProperty != null) {
            return enforceProperty;
        }
        return !environment.acceptsProfiles(Profiles.of("test"));
    }

    public void sendPublicOtp(String scene, String target, String clientIp) {
        String normalizedScene = normalizeScene(scene);
        if (!PUBLIC_SCENES.contains(normalizedScene)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的公开验证码场景: " + normalizedScene);
        }
        sendOtpInternal(normalizedScene, target, clientIp);
    }

    public void sendMemberOtp(String scene, String target, String clientIp) {
        String normalizedScene = normalizeScene(scene);
        if (!MEMBER_SCENES.contains(normalizedScene)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的会员验证码场景: " + normalizedScene);
        }
        sendOtpInternal(normalizedScene, target, clientIp);
    }

    public void verifyAndConsume(String scene, String target, String code) {
        String normalizedScene = normalizeScene(scene);
        String normalizedTarget = normalizeTarget(target);
        if (!StringUtils.hasText(code)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "验证码不能为空");
        }
        String keySuffix = normalizedScene + ":" + normalizedTarget;
        if (isLocked(keySuffix)) {
            throw new BizException(ErrorCode.FORBIDDEN, "验证码错误次数过多，请 15 分钟后再试");
        }

        String codeKey = PREFIX_CODE + keySuffix;
        String expected = getString(codeKey);
        if (!StringUtils.hasText(expected) || !expected.equals(code.trim())) {
            recordVerifyFail(keySuffix);
            throw new BizException(ErrorCode.PARAM_ERROR, "验证码错误或已过期");
        }

        deleteKey(codeKey);
        deleteKey(PREFIX_FAIL + keySuffix);
        deleteKey(PREFIX_LOCK + keySuffix);
    }

    private void sendOtpInternal(String scene, String rawTarget, String clientIp) {
        String target = normalizeTarget(rawTarget);
        boolean isEmail = target.contains("@");
        validateTargetFormat(target, isEmail);

        String keySuffix = scene + ":" + target;
        if (isLocked(keySuffix)) {
            throw new BizException(ErrorCode.FORBIDDEN, "验证码验证已被锁定，请 15 分钟后再试");
        }
        if (hasKey(PREFIX_COOLDOWN + keySuffix)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "发送过于频繁，请 60 秒后再试");
        }

        String ipKey = PREFIX_IP + (StringUtils.hasText(clientIp) ? clientIp.trim() : "unknown");
        long ipCount = incrementWithTtl(ipKey, IP_WINDOW_TTL);
        if (ipCount > ipLimitPerMin) {
            throw new BizException(ErrorCode.FORBIDDEN, "请求过于频繁，请稍后再试");
        }

        String day = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE);
        String dailyKey = PREFIX_DAILY + keySuffix + ":" + day;
        long dailyCount = incrementWithTtl(dailyKey, Duration.ofHours(25));
        if (dailyCount > dailyLimit) {
            throw new BizException(ErrorCode.BIZ_ERROR, "今日验证码发送次数已达上限");
        }

        String otpCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        setString(PREFIX_CODE + keySuffix, otpCode, CODE_TTL);
        setString(PREFIX_COOLDOWN + keySuffix, "1", COOLDOWN_TTL);

        String channelType = isEmail ? "EMAIL" : "SMS";
        String content = "您的验证码为 " + otpCode + "，5分钟内有效，请勿泄露给他人。";
        NotifySendResult result = notifySendApi.send(channelType, target, content, "OTP_" + scene);
        if (result == null || !result.isSuccess()) {
            String err = result != null && StringUtils.hasText(result.getErrorMsg())
                    ? result.getErrorMsg() : "消息通道发送失败";
            throw new BizException(ErrorCode.BIZ_ERROR, "验证码发送失败: " + err);
        }
    }

    private void validateTargetFormat(String target, boolean isEmail) {
        if (isEmail) {
            if (target.length() > 120 || !target.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) {
                throw new BizException(ErrorCode.PARAM_ERROR, "邮箱格式不正确");
            }
        } else if (!target.matches("^[+]?[0-9\\-]{6,20}$")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "手机号格式不正确");
        }
    }

    private String normalizeScene(String scene) {
        if (!StringUtils.hasText(scene)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "验证码场景不能为空");
        }
        return scene.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeTarget(String target) {
        if (!StringUtils.hasText(target)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "接收目标不能为空");
        }
        String trimmed = target.trim();
        return trimmed.contains("@") ? trimmed.toLowerCase(Locale.ROOT) : trimmed;
    }

    private boolean isLocked(String keySuffix) {
        return hasKey(PREFIX_LOCK + keySuffix);
    }

    private void recordVerifyFail(String keySuffix) {
        long fails = incrementWithTtl(PREFIX_FAIL + keySuffix, LOCK_TTL);
        if (fails >= MAX_VERIFY_FAILS) {
            setString(PREFIX_LOCK + keySuffix, "1", LOCK_TTL);
        }
    }

    private String getString(String key) {
        StringRedisTemplate redis = stringRedisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                return redis.opsForValue().get(key);
            } catch (Exception ex) {
                log.debug("Redis get failed for {}: {}", key, ex.getMessage());
            }
        }
        LocalEntry entry = localStore.get(key);
        if (entry == null || entry.isExpired()) {
            localStore.remove(key);
            return null;
        }
        return entry.value;
    }

    private void setString(String key, String value, Duration ttl) {
        StringRedisTemplate redis = stringRedisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                redis.opsForValue().set(key, value, ttl);
                return;
            } catch (Exception ex) {
                log.debug("Redis set failed for {}: {}", key, ex.getMessage());
            }
        }
        localStore.put(key, new LocalEntry(value, System.currentTimeMillis() + ttl.toMillis()));
    }

    private boolean hasKey(String key) {
        return getString(key) != null;
    }

    private void deleteKey(String key) {
        StringRedisTemplate redis = stringRedisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                redis.delete(key);
                return;
            } catch (Exception ex) {
                log.debug("Redis delete failed for {}: {}", key, ex.getMessage());
            }
        }
        localStore.remove(key);
    }

    private long incrementWithTtl(String key, Duration ttl) {
        StringRedisTemplate redis = stringRedisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                Long val = redis.opsForValue().increment(key);
                if (val != null && val == 1L) {
                    redis.expire(key, ttl);
                }
                return val != null ? val : 1L;
            } catch (Exception ex) {
                log.debug("Redis incr failed for {}: {}", key, ex.getMessage());
            }
        }
        long now = System.currentTimeMillis();
        LocalEntry updated = localStore.compute(key, (k, existing) -> {
            if (existing == null || existing.expiresAt <= now) {
                return new LocalEntry("1", now + ttl.toMillis());
            }
            long next = Long.parseLong(existing.value) + 1;
            return new LocalEntry(String.valueOf(next), existing.expiresAt);
        });
        return Long.parseLong(updated.value);
    }

    private record LocalEntry(String value, long expiresAt) {
        boolean isExpired() {
            return System.currentTimeMillis() >= expiresAt;
        }
    }
}
