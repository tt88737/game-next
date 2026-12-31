package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.LegalConsentApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletInitApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.JwtTokenProvider;
import com.gamenext.common.security.LoginUser;
import com.gamenext.member.dto.ForgetPasswordReq;
import com.gamenext.member.dto.H5AuthResp;
import com.gamenext.member.dto.H5LoginReq;
import com.gamenext.member.dto.H5RegisterReq;
import com.gamenext.member.entity.MemberAgentRelation;
import com.gamenext.member.entity.MemberRebateWallet;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.entity.MemberWashPool;
import com.gamenext.member.mapper.MemberAgentRelationMapper;
import com.gamenext.member.mapper.MemberRebateWalletMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import com.gamenext.member.mapper.MemberWashPoolMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberAuthService {

    private static final String INVITE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_LOGIN_FAILURES = 5;
    private static final int FORGET_PWD_MAX_FAILS = 5;
    private static final long LOCK_MINUTES = 15L;
    private static final long REGISTER_RATE_WINDOW_SECONDS = 60L;
    private static final int MAX_LOCAL_CACHE_SIZE = 10_000;

    private static final String REDIS_LOGIN_FAIL_PREFIX = "h5:login:fail:";
    private static final String REDIS_REGISTER_IP_PREFIX = "h5:register:ip:";
    private static final String REDIS_FORGET_PWD_FAIL_PREFIX = "h5:forget-pwd:fail:";

    private final MemberUserMapper memberUserMapper;
    private final MemberAgentRelationMapper agentRelationMapper;
    private final MemberRebateWalletMapper rebateWalletMapper;
    private final MemberWashPoolMapper washPoolMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final WalletInitApi walletInitApi;
    private final MemberRiskService memberRiskService;
    private final OtpService otpService;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final LegalConsentApi legalConsentApi;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<StringRedisTemplate> stringRedisTemplateProvider;

    @Value("${game-next.auth.register-rate-limit-max:5}")
    private int registerRateLimitMax = 5;

    private final ConcurrentHashMap<String, LocalFailState> localLoginFailMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LocalFailState> localForgetPwdFailMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Long>> localRegisterIpWindowMap = new ConcurrentHashMap<>();

    @Transactional(rollbackFor = Exception.class)
    public H5AuthResp register(H5RegisterReq req) {
        return register(req, null, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public H5AuthResp register(H5RegisterReq req, String clientIp) {
        return register(req, clientIp, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public H5AuthResp register(H5RegisterReq req, String clientIp, String userAgent, String deviceFp) {
        checkRegisterIpRateLimit(clientIp);
        String account = req.getAccount().trim();
        validateRegisterFeaturePolicy(account, req.getInviteCode());
        String requireAgeTermsRaw = sysConfigQueryApi.getString("compliance_require_age_terms", "0");
        boolean requireAgeTerms = "1".equals(requireAgeTermsRaw) || "true".equalsIgnoreCase(requireAgeTermsRaw);
        if (requireAgeTerms && !Boolean.TRUE.equals(req.getAcceptTerms())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请确认已年满 18 周岁并同意服务条款与隐私政策");
        }
        Long count = memberUserMapper.selectCount(
                new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getAccount, account)
        );
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "会员账号已存在");
        }

        Long parentId = 0L;
        if (StringUtils.hasText(req.getInviteCode())) {
            String inputCode = req.getInviteCode().trim().toUpperCase();
            MemberUser parent = memberUserMapper.selectOne(
                    new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getInviteCode, inputCode)
            );
            if (parent == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "邀请码不存在");
            }
            parentId = parent.getId();
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String myInviteCode = generateUniqueInviteCode();

        MemberUser user = new MemberUser();
        user.setAccount(account);
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setNickname(StringUtils.hasText(req.getNickname()) ? req.getNickname().trim() : account);
        user.setStatus(1);
        user.setInviteCode(myInviteCode);
        if (StringUtils.hasText(req.getChannelCode())) {
            user.setChannelCode(req.getChannelCode().trim());
        }
        user.setParentId(parentId);
        user.setVipLevel(0);
        user.setVipExp(0L);
        user.setAvatar("avatar-1");
        user.setTotpEnabled(0);
        user.setCreateTime(now);
        user.setUpdateTime(now);
        memberUserMapper.insert(user);

        walletInitApi.initWallet(user.getId());
        initGrowthWallets(user.getId(), now);

        if (parentId > 0) {
            buildAgentClosure(user.getId(), parentId, now);
        }

        String effectiveFp = StringUtils.hasText(deviceFp) ? deviceFp : req.getDeviceFp();
        memberRiskService.recordLoginSuccess(user.getId(), user.getAccount(), clientIp, userAgent, effectiveFp);

        if (Boolean.TRUE.equals(req.getAcceptTerms())) {
            String reqLocale = StringUtils.hasText(req.getLocale()) ? req.getLocale().trim() : "zh-CN";
            String termsVer = StringUtils.hasText(req.getTermsVersion())
                    ? req.getTermsVersion().trim()
                    : legalConsentApi.getPublishedVersion("TERMS", reqLocale);
            String privacyVer = StringUtils.hasText(req.getPrivacyVersion())
                    ? req.getPrivacyVersion().trim()
                    : legalConsentApi.getPublishedVersion("PRIVACY", reqLocale);
            if (StringUtils.hasText(termsVer)) {
                legalConsentApi.recordConsent(user.getId(), "TERMS", termsVer, clientIp);
            }
            if (StringUtils.hasText(privacyVer)) {
                legalConsentApi.recordConsent(user.getId(), "PRIVACY", privacyVer, clientIp);
            }
        }

        String token = jwtTokenProvider.generateToken(
                new LoginUser(user.getId(), user.getAccount(), LoginUser.TYPE_H5, List.of("MEMBER"))
        );
        return new H5AuthResp(token, user.getId(), user.getAccount(), user.getNickname(), user.getInviteCode());
    }

    public H5AuthResp login(H5LoginReq req) {
        return login(req, null, null, null);
    }

    public H5AuthResp login(H5LoginReq req, String loginIp, String userAgent) {
        return login(req, loginIp, userAgent, null);
    }

    public H5AuthResp login(H5LoginReq req, String loginIp, String userAgent, String deviceFp) {
        String account = req.getAccount().trim();
        String rateLimitKey = account.toLowerCase(Locale.ROOT);
        if (isFailLocked(REDIS_LOGIN_FAIL_PREFIX, localLoginFailMap, rateLimitKey, MAX_LOGIN_FAILURES)) {
            throw new BizException(ErrorCode.FORBIDDEN, "登录失败次数过多，请 15 分钟后再试");
        }

        MemberUser user = memberUserMapper.selectOne(
                new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getAccount, account)
        );
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            recordFail(REDIS_LOGIN_FAIL_PREFIX, localLoginFailMap, rateLimitKey, MAX_LOGIN_FAILURES, Duration.ofMinutes(LOCK_MINUTES));
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "该会员账号已被冻结");
        }
        clearFails(REDIS_LOGIN_FAIL_PREFIX, localLoginFailMap, rateLimitKey);
        String effectiveFp = StringUtils.hasText(deviceFp) ? deviceFp : req.getDeviceFp();
        memberRiskService.recordLoginSuccess(user.getId(), user.getAccount(), loginIp, userAgent, effectiveFp);
        String token = jwtTokenProvider.generateToken(
                new LoginUser(user.getId(), user.getAccount(), LoginUser.TYPE_H5, List.of("MEMBER"))
        );
        return new H5AuthResp(token, user.getId(), user.getAccount(), user.getNickname(), user.getInviteCode());
    }

    @Transactional(rollbackFor = Exception.class)
    public void forgetPassword(ForgetPasswordReq req) {
        String account = req.getAccount().trim();
        String contact = req.getContact().trim();
        String rateKey = account.toLowerCase(Locale.ROOT);
        if (isFailLocked(REDIS_FORGET_PWD_FAIL_PREFIX, localForgetPwdFailMap, rateKey, FORGET_PWD_MAX_FAILS)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "找回密码验证失败次数过多，请 15 分钟后再试");
        }

        MemberUser user = memberUserMapper.selectOne(
                new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getAccount, account)
        );
        if (user == null) {
            recordFail(REDIS_FORGET_PWD_FAIL_PREFIX, localForgetPwdFailMap, rateKey, FORGET_PWD_MAX_FAILS, Duration.ofMinutes(LOCK_MINUTES));
            throw new BizException(ErrorCode.NOT_FOUND, "会员账号不存在");
        }
        boolean hasPhone = StringUtils.hasText(user.getPhone());
        boolean hasEmail = StringUtils.hasText(user.getEmail());
        if (!hasPhone && !hasEmail) {
            recordFail(REDIS_FORGET_PWD_FAIL_PREFIX, localForgetPwdFailMap, rateKey, FORGET_PWD_MAX_FAILS, Duration.ofMinutes(LOCK_MINUTES));
            throw new BizException(ErrorCode.BIZ_ERROR, "该账号尚未绑定手机或邮箱，无法自助找回密码");
        }
        boolean phoneMatched = hasPhone && user.getPhone().trim().equals(contact);
        boolean emailMatched = hasEmail && user.getEmail().trim().equalsIgnoreCase(contact);
        if (!phoneMatched && !emailMatched) {
            recordFail(REDIS_FORGET_PWD_FAIL_PREFIX, localForgetPwdFailMap, rateKey, FORGET_PWD_MAX_FAILS, Duration.ofMinutes(LOCK_MINUTES));
            throw new BizException(ErrorCode.PARAM_ERROR, "预留手机号或邮箱与账号不匹配");
        }
        if (StringUtils.hasText(req.getOtpCode())) {
            String verifiedTarget = phoneMatched ? user.getPhone().trim() : user.getEmail().trim();
            otpService.verifyAndConsume(OtpService.SCENE_FORGET_PWD, verifiedTarget, req.getOtpCode().trim());
        } else if (otpService.isOtpEnforced()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请填写验证码");
        }
        clearFails(REDIS_FORGET_PWD_FAIL_PREFIX, localForgetPwdFailMap, rateKey);
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    private void validateRegisterFeaturePolicy(String account, String inviteCode) {
        String json = sysConfigQueryApi.getString("site_feature_flags_json", null);
        if (!StringUtils.hasText(json)) {
            return;
        }
        try {
            Map<String, Object> flags = objectMapper.readValue(json, new TypeReference<>() {});
            boolean requireInviteCode = Boolean.TRUE.equals(flags.get("requireInviteCode"))
                    || "true".equalsIgnoreCase(String.valueOf(flags.get("requireInviteCode")));
            if (requireInviteCode && !StringUtils.hasText(inviteCode)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "当前站点注册需要填写邀请码");
            }
            Object modeRaw = flags.get("registerMode");
            if (modeRaw instanceof String mode) {
                String normalized = mode.trim().toUpperCase(Locale.ROOT);
                if ("PHONE_ONLY".equals(normalized) && !account.matches("^\\+?[0-9]{7,15}$")) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "当前站点仅支持手机号注册");
                }
                if ("EMAIL_ONLY".equals(normalized) && !account.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "当前站点仅支持邮箱注册");
                }
                if ("USERNAME_ONLY".equals(normalized) && (!account.matches("^[a-zA-Z][a-zA-Z0-9_]{3,19}$"))) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "当前站点仅支持字母开头的普通账号注册（4~20位字母数字下划线）");
                }
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("解析站点注册策略失败，已拒绝注册以保证安全: {}", ex.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "站点注册策略配置异常，请稍后重试");
        }
    }

    private void checkRegisterIpRateLimit(String clientIp) {
        String ipKey = StringUtils.hasText(clientIp) ? clientIp.trim() : "unknown";
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String redisKey = REDIS_REGISTER_IP_PREFIX + ipKey;
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null && count == 1L) {
                    redisTemplate.expire(redisKey, Duration.ofSeconds(REGISTER_RATE_WINDOW_SECONDS));
                }
                if (count != null && count > registerRateLimitMax) {
                    throw new BizException(ErrorCode.FORBIDDEN, "注册过于频繁，请 1 分钟后再试");
                }
                return;
            } catch (BizException ex) {
                throw ex;
            } catch (Exception ex) {
                log.debug("写入 Redis 注册频控计数失败，降级本地滑动窗口: {}", ex.getMessage());
            }
        }

        long now = System.currentTimeMillis();
        long cutoff = now - Duration.ofSeconds(REGISTER_RATE_WINDOW_SECONDS).toMillis();
        evictIfNeededRegisterWindow(cutoff);
        boolean[] exceeded = {false};
        localRegisterIpWindowMap.compute(ipKey, (k, existing) -> {
            Deque<Long> deque = existing != null ? existing : new ArrayDeque<>();
            while (!deque.isEmpty() && deque.peekFirst() <= cutoff) {
                deque.pollFirst();
            }
            if (deque.size() >= registerRateLimitMax) {
                exceeded[0] = true;
                return deque;
            }
            deque.addLast(now);
            return deque;
        });
        if (exceeded[0]) {
            throw new BizException(ErrorCode.FORBIDDEN, "注册过于频繁，请 1 分钟后再试");
        }
    }

    private boolean isFailLocked(String redisPrefix,
                                 ConcurrentHashMap<String, LocalFailState> localMap,
                                 String key,
                                 int maxFailures) {
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String val = redisTemplate.opsForValue().get(redisPrefix + key);
                if (val != null) {
                    return Integer.parseInt(val) >= maxFailures;
                }
                return false;
            } catch (Exception ex) {
                log.debug("读取 Redis 失败计数失败，降级本地计数: {}", ex.getMessage());
            }
        }
        LocalFailState state = localMap.get(key);
        if (state == null) {
            return false;
        }
        if (state.expireAtMillis() <= System.currentTimeMillis()) {
            localMap.remove(key, state);
            return false;
        }
        return state.count() >= maxFailures;
    }

    private void recordFail(String redisPrefix,
                            ConcurrentHashMap<String, LocalFailState> localMap,
                            String key,
                            int maxFailures,
                            Duration ttl) {
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String redisKey = redisPrefix + key;
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null && (count == 1L || count >= maxFailures)) {
                    redisTemplate.expire(redisKey, ttl);
                }
                return;
            } catch (Exception ex) {
                log.debug("写入 Redis 失败计数失败，降级本地计数: {}", ex.getMessage());
            }
        }
        long now = System.currentTimeMillis();
        long expireAt = now + ttl.toMillis();
        evictIfNeededFailMap(localMap, now);
        localMap.compute(key, (k, existing) -> {
            if (existing == null || existing.expireAtMillis() <= now) {
                return new LocalFailState(1, expireAt);
            }
            return new LocalFailState(existing.count() + 1, expireAt);
        });
    }

    private void clearFails(String redisPrefix,
                            ConcurrentHashMap<String, LocalFailState> localMap,
                            String key) {
        if (!StringUtils.hasText(key)) {
            return;
        }
        localMap.remove(key);
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(redisPrefix + key);
            } catch (Exception ex) {
                log.debug("清理 Redis 失败计数失败，已忽略: {}", ex.getMessage());
            }
        }
    }

    private void evictIfNeededFailMap(ConcurrentHashMap<String, LocalFailState> map, long now) {
        if (map.size() < MAX_LOCAL_CACHE_SIZE) {
            return;
        }
        map.entrySet().removeIf(entry -> entry.getValue().expireAtMillis() <= now);
        if (map.size() >= MAX_LOCAL_CACHE_SIZE) {
            Iterator<String> it = map.keySet().iterator();
            int toRemove = map.size() - MAX_LOCAL_CACHE_SIZE + 1;
            while (it.hasNext() && toRemove > 0) {
                it.next();
                it.remove();
                toRemove--;
            }
        }
    }

    private void evictIfNeededRegisterWindow(long cutoff) {
        if (localRegisterIpWindowMap.size() < MAX_LOCAL_CACHE_SIZE) {
            return;
        }
        localRegisterIpWindowMap.entrySet().removeIf(entry -> {
            Deque<Long> deque = entry.getValue();
            return deque.isEmpty() || deque.peekLast() <= cutoff;
        });
        if (localRegisterIpWindowMap.size() >= MAX_LOCAL_CACHE_SIZE) {
            Iterator<String> it = localRegisterIpWindowMap.keySet().iterator();
            int toRemove = localRegisterIpWindowMap.size() - MAX_LOCAL_CACHE_SIZE + 1;
            while (it.hasNext() && toRemove > 0) {
                it.next();
                it.remove();
                toRemove--;
            }
        }
    }

    private record LocalFailState(int count, long expireAtMillis) {
    }

    private void initGrowthWallets(Long userId, LocalDateTime now) {
        BigDecimal zero = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        MemberRebateWallet rebateWallet = new MemberRebateWallet();
        rebateWallet.setUserId(userId);
        rebateWallet.setPendingAmount(zero);
        rebateWallet.setTotalClaimedAmount(zero);
        rebateWallet.setUpdateTime(now);
        rebateWalletMapper.insert(rebateWallet);

        MemberWashPool washPool = new MemberWashPool();
        washPool.setUserId(userId);
        washPool.setPendingBetAmount(zero);
        washPool.setTotalWashedAmount(zero);
        washPool.setUpdateTime(now);
        washPoolMapper.insert(washPool);
    }

    private void buildAgentClosure(Long userId, Long parentId, LocalDateTime now) {
        MemberAgentRelation direct = new MemberAgentRelation();
        direct.setUserId(userId);
        direct.setAncestorId(parentId);
        direct.setDistance(1);
        direct.setCreateTime(now);
        agentRelationMapper.insert(direct);

        List<MemberAgentRelation> ancestors = agentRelationMapper.selectList(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getUserId, parentId)
                        .lt(MemberAgentRelation::getDistance, 6)
        );
        for (MemberAgentRelation anc : ancestors) {
            MemberAgentRelation rel = new MemberAgentRelation();
            rel.setUserId(userId);
            rel.setAncestorId(anc.getAncestorId());
            rel.setDistance(anc.getDistance() + 1);
            rel.setCreateTime(now);
            agentRelationMapper.insert(rel);
        }
    }

    private String generateUniqueInviteCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 8; i++) {
                sb.append(INVITE_CHARS.charAt(RANDOM.nextInt(INVITE_CHARS.length())));
            }
            String candidate = sb.toString();
            Long exists = memberUserMapper.selectCount(
                    new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getInviteCode, candidate)
            );
            if (exists == null || exists == 0) {
                return candidate;
            }
        }
        throw new BizException(ErrorCode.SYSTEM_ERROR, "生成邀请码失败，请重试");
    }
}
