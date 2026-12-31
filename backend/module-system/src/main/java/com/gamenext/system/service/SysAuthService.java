package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.JwtTokenProvider;
import com.gamenext.common.security.LoginUser;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.common.util.TotpUtils;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.SysMenu;
import com.gamenext.system.entity.SysRole;
import com.gamenext.system.entity.SysUser;
import com.gamenext.system.mapper.SysMenuMapper;
import com.gamenext.system.mapper.SysRoleMapper;
import com.gamenext.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SysAuthService {

    private static final int MAX_LOGIN_FAILURES = 5;
    private static final int MAX_BIND_TOKEN_FAILURES = 5;
    private static final long LOCK_MINUTES = 15L;
    private static final long BIND_TOKEN_MINUTES = 5L;
    private static final String REDIS_FAIL_KEY_PREFIX = "admin:login:fail:";
    private static final String REDIS_BIND_KEY_PREFIX = "admin:2fa:bind:";
    private static final String REDIS_BIND_FAIL_KEY_PREFIX = "admin:2fa:bind:fail:";

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysMenuMapper sysMenuMapper;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final ObjectProvider<StringRedisTemplate> stringRedisTemplateProvider;

    private final ConcurrentHashMap<String, LocalFailState> localFailMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BindTokenState> localBindTokenMap = new ConcurrentHashMap<>();

    public AdminLoginResp login(AdminLoginReq req) {
        String username = req.getUsername().trim();
        String rateLimitKey = username.toLowerCase(java.util.Locale.ROOT);
        if (isAccountLocked(rateLimitKey)) {
            throw new BizException(ErrorCode.FORBIDDEN, "登录失败次数过多，请 15 分钟后再试");
        }

        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)
        );
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            recordLoginFailure(rateLimitKey);
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "该管理账号已被禁用");
        }

        boolean globalEnabled = "true".equalsIgnoreCase(
                sysConfigQueryApi.getString(SysUserService.CONFIG_KEY_ADMIN_GOOGLE_AUTH, "false")
        );
        boolean userEnabled = Integer.valueOf(1).equals(user.getTotpEnabled());
        boolean userBound = userEnabled && StringUtils.hasText(user.getTotpSecret());

        if (globalEnabled && !userBound) {
            clearLoginFailures(rateLimitKey);
            String secret = user.getTotpSecret();
            if (!StringUtils.hasText(secret)) {
                secret = TotpUtils.generateSecret();
                sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                        .eq(SysUser::getId, user.getId())
                        .set(SysUser::getTotpSecret, secret)
                        .set(SysUser::getTotpEnabled, 0)
                        .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
            }
            String bindToken = issueBindToken(user.getId());
            String otpauthUrl = TotpUtils.buildOtpAuthUrl(SysUserService.TOTP_ISSUER, user.getUsername(), secret);
            AdminLoginResp resp = new AdminLoginResp();
            resp.setUserId(user.getId());
            resp.setUsername(user.getUsername());
            resp.setNickname(user.getNickname());
            resp.setNeedTotpBind(true);
            resp.setNeedTotpCode(false);
            resp.setBindToken(bindToken);
            resp.setTotpSecret(secret);
            resp.setOtpauthUrl(otpauthUrl);
            return resp;
        }

        if ((globalEnabled || userEnabled) && StringUtils.hasText(user.getTotpSecret())) {
            if (!StringUtils.hasText(req.getTotpCode())) {
                AdminLoginResp resp = new AdminLoginResp();
                resp.setUserId(user.getId());
                resp.setUsername(user.getUsername());
                resp.setNickname(user.getNickname());
                resp.setNeedTotpCode(true);
                resp.setNeedTotpBind(false);
                return resp;
            }
            if (!TotpUtils.verifyCode(user.getTotpSecret(), req.getTotpCode())) {
                recordLoginFailure(rateLimitKey);
                throw new BizException(ErrorCode.BIZ_ERROR, "谷歌二步验证码错误");
            }
        }

        clearLoginFailures(rateLimitKey);
        return issueAdminLoginResp(user);
    }

    public AdminLoginResp bindAndLogin(AdminTotpBindLoginReq req) {
        String bindToken = req.getBindToken().trim();
        Long userId = resolveBindTokenUserId(bindToken);
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "绑定令牌无效或已过期，请重新登录");
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "管理员账号不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "该管理账号已被禁用");
        }
        if (!StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未找到待绑定的2FA密钥，请重新登录");
        }
        if (!TotpUtils.verifyCode(user.getTotpSecret(), req.getTotpCode())) {
            int failCount = recordBindTokenFailure(bindToken);
            if (failCount >= MAX_BIND_TOKEN_FAILURES) {
                invalidateBindToken(bindToken);
                throw new BizException(ErrorCode.UNAUTHORIZED, "谷歌二步验证码连续错误次数过多，请重新登录");
            }
            throw new BizException(ErrorCode.BIZ_ERROR, "谷歌二步验证码错误");
        }

        if (!consumeBindToken(bindToken)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "绑定令牌无效或已被使用，请重新登录");
        }

        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getTotpEnabled, 1)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
        return issueAdminLoginResp(user);
    }

    private AdminLoginResp issueAdminLoginResp(SysUser user) {
        List<SysRole> roles = sysRoleMapper.selectRolesByUserId(user.getId());
        List<String> roleCodes = roles.stream().map(SysRole::getRoleCode).toList();
        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), LoginUser.TYPE_ADMIN, roleCodes);
        String token = jwtTokenProvider.generateToken(loginUser);
        List<String> permissions = getPermissionsForUser(user.getId(), roleCodes);
        return new AdminLoginResp(token, user.getId(), user.getUsername(), user.getNickname(), roleCodes, permissions);
    }

    private String issueBindToken(Long userId) {
        String token = UUID.randomUUID().toString().replace("-", "");
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(
                        REDIS_BIND_KEY_PREFIX + token,
                        String.valueOf(userId),
                        Duration.ofMinutes(BIND_TOKEN_MINUTES)
                );
                return token;
            } catch (Exception ex) {
                log.debug("写入 Redis 2FA 绑定令牌失败，降级本地缓存: {}", ex.getMessage());
            }
        }
        long expireAt = System.currentTimeMillis() + Duration.ofMinutes(BIND_TOKEN_MINUTES).toMillis();
        localBindTokenMap.put(token, new BindTokenState(userId, expireAt, new AtomicInteger(0)));
        return token;
    }

    private Long resolveBindTokenUserId(String token) {
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String val = redisTemplate.opsForValue().get(REDIS_BIND_KEY_PREFIX + token);
                if (StringUtils.hasText(val)) {
                    return Long.parseLong(val);
                }
            } catch (Exception ex) {
                log.debug("读取 Redis 2FA 绑定令牌失败，降级本地缓存: {}", ex.getMessage());
            }
        }
        BindTokenState state = localBindTokenMap.get(token);
        if (state == null) {
            return null;
        }
        if (state.expireAtMillis() <= System.currentTimeMillis()) {
            localBindTokenMap.remove(token, state);
            return null;
        }
        return state.userId();
    }

    private int recordBindTokenFailure(String token) {
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String failKey = REDIS_BIND_FAIL_KEY_PREFIX + token;
                Long count = redisTemplate.opsForValue().increment(failKey);
                if (count != null && count == 1L) {
                    redisTemplate.expire(failKey, Duration.ofMinutes(BIND_TOKEN_MINUTES));
                }
                return count == null ? 1 : count.intValue();
            } catch (Exception ex) {
                log.debug("写入 Redis 2FA 绑定失败计数失败，降级本地计数: {}", ex.getMessage());
            }
        }
        BindTokenState state = localBindTokenMap.get(token);
        if (state == null) {
            return MAX_BIND_TOKEN_FAILURES;
        }
        return state.failCount().incrementAndGet();
    }

    private boolean consumeBindToken(String token) {
        boolean consumed = false;
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                Boolean deleted = redisTemplate.delete(REDIS_BIND_KEY_PREFIX + token);
                redisTemplate.delete(REDIS_BIND_FAIL_KEY_PREFIX + token);
                if (Boolean.TRUE.equals(deleted)) {
                    consumed = true;
                }
            } catch (Exception ex) {
                log.debug("原子消费 Redis 2FA 绑定令牌失败，降级本地消费: {}", ex.getMessage());
            }
        }
        BindTokenState removed = localBindTokenMap.remove(token);
        if (removed != null && removed.expireAtMillis() > System.currentTimeMillis()) {
            consumed = true;
        }
        return consumed;
    }

    private void invalidateBindToken(String token) {
        localBindTokenMap.remove(token);
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(REDIS_BIND_KEY_PREFIX + token);
                redisTemplate.delete(REDIS_BIND_FAIL_KEY_PREFIX + token);
            } catch (Exception ex) {
                log.debug("删除 Redis 2FA 绑定令牌失败，已忽略: {}", ex.getMessage());
            }
        }
    }

    public void clearLoginFailures(String username) {
        if (!StringUtils.hasText(username)) {
            return;
        }
        String key = username.trim();
        localFailMap.remove(key);
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(REDIS_FAIL_KEY_PREFIX + key);
            } catch (Exception ex) {
                log.debug("清理 Redis 登录失败计数失败，已忽略: {}", ex.getMessage());
            }
        }
    }

    private boolean isAccountLocked(String username) {
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String val = redisTemplate.opsForValue().get(REDIS_FAIL_KEY_PREFIX + username);
                if (val != null) {
                    return Integer.parseInt(val) >= MAX_LOGIN_FAILURES;
                }
                return false;
            } catch (Exception ex) {
                log.debug("读取 Redis 登录失败计数失败，降级本地计数: {}", ex.getMessage());
            }
        }
        LocalFailState state = localFailMap.get(username);
        if (state == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (state.expireAtMillis <= now) {
            localFailMap.remove(username, state);
            return false;
        }
        return state.count >= MAX_LOGIN_FAILURES;
    }

    private void recordLoginFailure(String username) {
        StringRedisTemplate redisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                String redisKey = REDIS_FAIL_KEY_PREFIX + username;
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null && count == 1L) {
                    redisTemplate.expire(redisKey, Duration.ofMinutes(LOCK_MINUTES));
                } else if (count != null && count >= MAX_LOGIN_FAILURES) {
                    redisTemplate.expire(redisKey, Duration.ofMinutes(LOCK_MINUTES));
                }
                return;
            } catch (Exception ex) {
                log.debug("写入 Redis 登录失败计数失败，降级本地计数: {}", ex.getMessage());
            }
        }
        long lockExpireAt = System.currentTimeMillis() + Duration.ofMinutes(LOCK_MINUTES).toMillis();
        localFailMap.compute(username, (k, existing) -> {
            long now = System.currentTimeMillis();
            if (existing == null || existing.expireAtMillis <= now) {
                return new LocalFailState(1, lockExpireAt);
            }
            return new LocalFailState(existing.count + 1, lockExpireAt);
        });
    }

    private record LocalFailState(int count, long expireAtMillis) {
    }

    private record BindTokenState(Long userId, long expireAtMillis, AtomicInteger failCount) {
    }

    public List<SysMenuVO> getCurrentUserMenus() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<SysMenu> menus = sysMenuMapper.selectMenusByUserId(userId).stream()
                .filter(m -> m.getMenuType() != null && (m.getMenuType() == 1 || m.getMenuType() == 2))
                .toList();
        return buildMenuTree(menus);
    }

    public List<String> getCurrentUserPermissions() {
        LoginUser loginUser = SecurityUtils.getCurrentUser();
        return getPermissionsForUser(loginUser.getUserId(), loginUser.getRoles());
    }

    public AdminProfileVO getCurrentProfile() {
        SysUser user = requireCurrentAdmin();
        return toAdminProfileVO(user);
    }

    public AdminProfileVO updateCurrentProfile(AdminProfileUpdateReq req) {
        SysUser user = requireCurrentAdmin();
        String nickname = req.getNickname().trim();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getNickname, nickname)
                .set(SysUser::getUpdateTime, now));
        user.setNickname(nickname);
        user.setUpdateTime(now);
        return toAdminProfileVO(user);
    }

    public void updateCurrentPassword(AdminPasswordUpdateReq req) {
        SysUser user = requireCurrentAdmin();
        if (!passwordEncoder.matches(req.getOldPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "原密码错误");
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getPasswordHash, passwordEncoder.encode(req.getNewPassword()))
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
    }

    public TotpSetupVO setupCurrentTotp() {
        SysUser user = requireCurrentAdmin();
        String secret = TotpUtils.generateSecret();
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getTotpSecret, secret)
                .set(SysUser::getTotpEnabled, 0)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
        String otpauthUrl = TotpUtils.buildOtpAuthUrl(SysUserService.TOTP_ISSUER, user.getUsername(), secret);
        return new TotpSetupVO(secret, otpauthUrl);
    }

    public void enableCurrentTotp(String code) {
        SysUser user = requireCurrentAdmin();
        if (!StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先生成2FA绑定密钥");
        }
        if (!TotpUtils.verifyCode(user.getTotpSecret(), code)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "谷歌二步验证码错误");
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getTotpEnabled, 1)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
    }

    public void updateCurrentTotpStatus(boolean enabled) {
        SysUser user = requireCurrentAdmin();
        if (enabled && !StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "尚未绑定2FA密钥，请先扫码绑定");
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getTotpEnabled, enabled ? 1 : 0)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
    }

    private SysUser requireCurrentAdmin() {
        Long userId = SecurityUtils.getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "管理员账号不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "管理员账号已被禁用");
        }
        return user;
    }

    private static final java.util.Set<String> HIGH_RISK_ROLE_CODES = java.util.Set.of(
            "SUPER_ADMIN", "FINANCE", "FINANCE_ADMIN", "OPS", "RISK_ADMIN"
    );

    private AdminProfileVO toAdminProfileVO(SysUser user) {
        List<SysRole> roles = sysRoleMapper.selectRolesByUserId(user.getId());
        List<String> roleNames = roles.stream()
                .map(r -> StringUtils.hasText(r.getRoleName()) ? r.getRoleName() : r.getRoleCode())
                .toList();
        List<String> roleCodes = roles.stream()
                .map(SysRole::getRoleCode)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        boolean totpBound = StringUtils.hasText(user.getTotpSecret());
        boolean totpEnabled = Integer.valueOf(1).equals(user.getTotpEnabled());
        String reqRaw = sysConfigQueryApi.getString("admin_require_2fa_high_risk", "0");
        boolean require2faHighRisk = "1".equals(reqRaw) || "true".equalsIgnoreCase(reqRaw);
        boolean isHighRiskRole = roleCodes.stream()
                .anyMatch(c -> HIGH_RISK_ROLE_CODES.contains(c.toUpperCase(java.util.Locale.ROOT)));

        AdminProfileVO vo = new AdminProfileVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setRoles(roleNames);
        vo.setRoleCodes(roleCodes);
        vo.setTotpBound(totpBound);
        vo.setTotpEnabled(totpEnabled);
        vo.setRequire2faHighRisk(require2faHighRisk);
        vo.setHighRiskRoleWithout2fa(isHighRiskRole && !totpEnabled);
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }

    private List<String> getPermissionsForUser(Long userId, List<String> roleCodes) {
        if (roleCodes != null && roleCodes.contains("SUPER_ADMIN")) {
            return List.of("*:*:*");
        }
        return sysMenuMapper.selectMenusByUserId(userId).stream()
                .map(SysMenu::getPermission)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    public static List<SysMenuVO> buildMenuTree(List<SysMenu> menus) {
        if (menus == null || menus.isEmpty()) {
            return List.of();
        }
        List<SysMenuVO> vos = menus.stream().map(m -> {
            SysMenuVO vo = new SysMenuVO();
            vo.setId(m.getId());
            vo.setParentId(m.getParentId());
            vo.setMenuName(m.getMenuName());
            vo.setPath(m.getPath());
            vo.setComponent(m.getComponent());
            vo.setIcon(m.getIcon());
            vo.setPermission(m.getPermission());
            vo.setMenuType(m.getMenuType());
            vo.setSortOrder(m.getSortOrder());
            vo.setVisible(m.getVisible());
            vo.setCreateTime(m.getCreateTime());
            return vo;
        }).toList();

        Map<Long, SysMenuVO> map = vos.stream().collect(Collectors.toMap(SysMenuVO::getId, v -> v));
        List<SysMenuVO> roots = new ArrayList<>();
        for (SysMenuVO vo : vos) {
            if (vo.getParentId() == null || vo.getParentId() == 0L) {
                roots.add(vo);
            } else {
                SysMenuVO parent = map.get(vo.getParentId());
                if (parent != null) {
                    parent.getChildren().add(vo);
                } else {
                    roots.add(vo);
                }
            }
        }
        return roots;
    }
}
