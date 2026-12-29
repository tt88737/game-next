package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.common.util.TotpUtils;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.SysConfig;
import com.gamenext.system.entity.SysMenu;
import com.gamenext.system.entity.SysRole;
import com.gamenext.system.entity.SysRoleMenu;
import com.gamenext.system.entity.SysUser;
import com.gamenext.system.entity.SysUserRole;
import com.gamenext.system.mapper.SysConfigMapper;
import com.gamenext.system.mapper.SysMenuMapper;
import com.gamenext.system.mapper.SysRoleMapper;
import com.gamenext.system.mapper.SysRoleMenuMapper;
import com.gamenext.system.mapper.SysUserMapper;
import com.gamenext.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SysUserService {

    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";
    private static final String SUPER_ADMIN_USERNAME = "admin";
    private static final long SUPER_ADMIN_ID = 1L;
    public static final String CONFIG_KEY_ADMIN_GOOGLE_AUTH = "admin_google_auth_enabled";
    public static final String TOTP_ISSUER = "GameNext Admin";

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMenuMapper sysRoleMenuMapper;
    private final SysMenuMapper sysMenuMapper;
    private final SysConfigMapper sysConfigMapper;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final PasswordEncoder passwordEncoder;

    public PageResult<SysUserVO> pageUsers(SysUserPageQuery query) {
        String searchKey = resolveUserSearchKey(query);
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .and(StringUtils.hasText(searchKey), w -> w
                        .like(SysUser::getUsername, searchKey)
                        .or()
                        .like(SysUser::getNickname, searchKey))
                .eq(query.getStatus() != null, SysUser::getStatus, query.getStatus())
                .orderByDesc(SysUser::getId);

        Page<SysUser> page = sysUserMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<SysUser> users = page.getRecords();
        if (users.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> userIds = users.stream().map(SysUser::getId).toList();
        List<SysUserRole> userRoles = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().in(SysUserRole::getUserId, userIds)
        );
        List<Long> roleIds = userRoles.stream().map(SysUserRole::getRoleId).distinct().toList();
        Map<Long, String> roleNameMap = roleIds.isEmpty()
                ? Collections.emptyMap()
                : sysRoleMapper.selectBatchIds(roleIds).stream()
                        .collect(Collectors.toMap(SysRole::getId, SysRole::getRoleName));

        Map<Long, List<Long>> userRoleIdsMap = userRoles.stream()
                .collect(Collectors.groupingBy(
                        SysUserRole::getUserId,
                        Collectors.mapping(SysUserRole::getRoleId, Collectors.toList())
                ));
        Map<Long, List<String>> userRoleNamesMap = userRoles.stream()
                .collect(Collectors.groupingBy(
                        SysUserRole::getUserId,
                        Collectors.mapping(ur -> roleNameMap.getOrDefault(ur.getRoleId(), ""), Collectors.toList())
                ));

        List<SysUserVO> vos = users.stream().map(u -> {
            SysUserVO vo = new SysUserVO();
            vo.setId(u.getId());
            vo.setUsername(u.getUsername());
            vo.setNickname(u.getNickname());
            vo.setStatus(u.getStatus());
            int totpEnabled = u.getTotpEnabled() == null ? 0 : u.getTotpEnabled();
            vo.setTotpEnabled(totpEnabled);
            vo.setTotpBound(StringUtils.hasText(u.getTotpSecret()));
            vo.setCreateTime(u.getCreateTime());
            vo.setRoleIds(userRoleIdsMap.getOrDefault(u.getId(), Collections.emptyList()));
            vo.setRoleNames(userRoleNamesMap.getOrDefault(u.getId(), Collections.emptyList()));
            return vo;
        }).toList();

        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createUser(SysUserCreateReq req) {
        String username = req.getUsername().trim();
        Long count = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)
        );
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "管理员用户名已存在");
        }

        List<Long> distinctRoleIds = validateAndDistinctRoleIds(req.getRoleIds());

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setNickname(req.getNickname().trim());
        user.setStatus(1);
        user.setTotpEnabled(0);
        user.setCreateTime(now);
        user.setUpdateTime(now);
        sysUserMapper.insert(user);

        for (Long roleId : distinctRoleIds) {
            sysUserRoleMapper.insert(new SysUserRole(user.getId(), roleId));
        }
        return user.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateUser(Long id, SysUserUpdateReq req) {
        SysUser user = requireUser(id);
        List<Long> distinctRoleIds = validateAndDistinctRoleIds(req.getRoleIds());
        if (isSuperAdminUser(user) && !hasSuperAdminRole(distinctRoleIds)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "不可移除内置超级管理员的超级管理员角色");
        }

        user.setNickname(req.getNickname().trim());
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysUserMapper.updateById(user);

        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        for (Long roleId : distinctRoleIds) {
            sysUserRoleMapper.insert(new SysUserRole(id, roleId));
        }
    }

    public void updateUserStatus(Long id, SysUserStatusReq req) {
        SysUser user = requireUser(id);
        if (req.getStatus() == 0) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (Objects.equals(id, currentUserId)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "不可禁用当前登录的管理员自身");
            }
            if (isSuperAdminUser(user)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "不可禁用超级管理员账号");
            }
        }
        user.setStatus(req.getStatus());
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysUserMapper.updateById(user);
    }

    public void resetPassword(Long id, SysUserResetPwdReq req) {
        SysUser user = requireUser(id);
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysUserMapper.updateById(user);
    }

    public boolean getGoogleAuthSwitch() {
        return "true".equalsIgnoreCase(sysConfigQueryApi.getString(CONFIG_KEY_ADMIN_GOOGLE_AUTH, "false"));
    }

    public void updateGoogleAuthSwitch(boolean enabled) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SysConfig existing = sysConfigMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>()
                        .eq(SysConfig::getConfigKey, CONFIG_KEY_ADMIN_GOOGLE_AUTH)
                        .last("LIMIT 1")
        );
        if (existing == null) {
            SysConfig config = new SysConfig();
            config.setConfigKey(CONFIG_KEY_ADMIN_GOOGLE_AUTH);
            config.setConfigName("后台登录谷歌二步验证开关");
            config.setConfigValue(String.valueOf(enabled));
            config.setConfigGroup("system");
            config.setRemark("开启后后台管理员登录强制校验Google 2FA（未绑定强制引导绑定）");
            config.setUpdateTime(now);
            sysConfigMapper.insert(config);
        } else {
            existing.setConfigValue(String.valueOf(enabled));
            existing.setUpdateTime(now);
            sysConfigMapper.updateById(existing);
        }
    }

    public TotpSetupVO setupUserTotp(Long id) {
        SysUser user = requireUser(id);
        String secret = TotpUtils.generateSecret();
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getTotpSecret, secret)
                .set(SysUser::getTotpEnabled, 0)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
        String otpauthUrl = TotpUtils.buildOtpAuthUrl(TOTP_ISSUER, user.getUsername(), secret);
        return new TotpSetupVO(secret, otpauthUrl);
    }

    public void enableUserTotp(Long id, String code) {
        SysUser user = requireUser(id);
        if (!StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先生成2FA绑定密钥");
        }
        if (!TotpUtils.verifyCode(user.getTotpSecret(), code)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "谷歌二步验证码错误");
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getTotpEnabled, 1)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
    }

    public void updateUserTotpStatus(Long id, boolean enabled) {
        SysUser user = requireUser(id);
        if (enabled && !StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该管理员尚未绑定2FA密钥，请先扫码绑定");
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getTotpEnabled, enabled ? 1 : 0)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
    }

    public void resetUserTotp(Long id) {
        requireUser(id);
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getTotpSecret, null)
                .set(SysUser::getTotpEnabled, 0)
                .set(SysUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC)));
    }

    public List<SysRoleVO> listRoles() {
        List<SysRole> roles = sysRoleMapper.selectList(
                new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId)
        );
        return roles.stream()
                .map(r -> new SysRoleVO(r.getId(), r.getRoleCode(), r.getRoleName(), r.getStatus()))
                .toList();
    }

    public Long createRole(SysRoleCreateReq req) {
        String roleCode = req.getRoleCode().trim();
        Long count = sysRoleMapper.selectCount(
                new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, roleCode)
        );
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setRoleCode(roleCode);
        role.setRoleName(req.getRoleName().trim());
        role.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        role.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysRoleMapper.insert(role);
        return role.getId();
    }

    public void updateRole(Long id, SysRoleUpdateReq req) {
        SysRole role = requireRole(id);
        if (req.getStatus() != null && req.getStatus() == 0 && isBuiltInSuperRole(role)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "不可禁用内置超级管理员角色");
        }
        role.setRoleName(req.getRoleName().trim());
        if (req.getStatus() != null) {
            role.setStatus(req.getStatus());
        }
        sysRoleMapper.updateById(role);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRole(Long id) {
        SysRole role = requireRole(id);
        if (isBuiltInSuperRole(role)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "不可删除内置超级管理员角色");
        }
        Long bindUserCount = sysUserRoleMapper.selectCount(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id)
        );
        if (bindUserCount != null && bindUserCount > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该角色已关联管理员，请先解除关联后再删除");
        }
        sysRoleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, id));
        sysRoleMapper.deleteById(id);
    }

    public List<Long> getRoleMenuIds(Long roleId) {
        requireRole(roleId);
        return sysRoleMenuMapper.selectList(
                        new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId)
                ).stream()
                .map(SysRoleMenu::getMenuId)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRoleMenus(Long roleId, SysRoleMenuAssignReq req) {
        SysRole role = requireRole(roleId);
        List<Long> distinctMenuIds = req.getMenuIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (isBuiltInSuperRole(role) && distinctMenuIds.isEmpty()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "内置超级管理员角色不可清空全部菜单权限");
        }
        if (!distinctMenuIds.isEmpty()) {
            List<SysMenu> menus = sysMenuMapper.selectBatchIds(distinctMenuIds);
            if (menus.size() != distinctMenuIds.size()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "存在无效的菜单 ID");
            }
        }
        sysRoleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getRoleId, roleId));
        for (Long menuId : distinctMenuIds) {
            sysRoleMenuMapper.insert(new SysRoleMenu(roleId, menuId));
        }
    }

    private String resolveUserSearchKey(SysUserPageQuery query) {
        if (StringUtils.hasText(query.getUsername())) {
            return query.getUsername().trim();
        }
        if (StringUtils.hasText(query.getAccount())) {
            return query.getAccount().trim();
        }
        if (StringUtils.hasText(query.getKeyword())) {
            return query.getKeyword().trim();
        }
        return null;
    }

    private SysUser requireUser(Long id) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "管理员不存在");
        }
        return user;
    }

    private SysRole requireRole(Long id) {
        SysRole role = sysRoleMapper.selectById(id);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        return role;
    }

    private List<Long> validateAndDistinctRoleIds(List<Long> roleIds) {
        List<Long> distinct = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "至少分配一个有效角色");
        }
        List<SysRole> roles = sysRoleMapper.selectBatchIds(distinct);
        if (roles.size() != distinct.size()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "存在无效的角色 ID");
        }
        return distinct;
    }

    private boolean isSuperAdminUser(SysUser user) {
        if (Objects.equals(user.getId(), SUPER_ADMIN_ID) || SUPER_ADMIN_USERNAME.equalsIgnoreCase(user.getUsername())) {
            return true;
        }
        List<SysRole> roles = sysRoleMapper.selectRolesByUserId(user.getId());
        return roles.stream().anyMatch(this::isBuiltInSuperRole);
    }

    private boolean hasSuperAdminRole(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return false;
        }
        return sysRoleMapper.selectBatchIds(roleIds).stream().anyMatch(this::isBuiltInSuperRole);
    }

    private boolean isBuiltInSuperRole(SysRole role) {
        return Objects.equals(role.getId(), SUPER_ADMIN_ID) || SUPER_ADMIN_ROLE_CODE.equalsIgnoreCase(role.getRoleCode());
    }
}
