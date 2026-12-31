package com.gamenext.system.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.SysI18nMessage;
import com.gamenext.system.entity.SysNotifyChannel;
import com.gamenext.system.entity.SysNotifyLog;
import com.gamenext.system.service.ComplianceConfigService;
import com.gamenext.system.service.SiteConfigService;
import com.gamenext.system.service.SysAreaCodeService;
import com.gamenext.system.service.SysAuditLogService;
import com.gamenext.system.service.SysConfigService;
import com.gamenext.system.service.SysI18nMessageService;
import com.gamenext.system.service.SysIpWhitelistService;
import com.gamenext.system.service.SysMenuService;
import com.gamenext.system.service.SysNotifyChannelService;
import com.gamenext.system.service.SysUserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/system")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminSystemController {

    private final SysUserService sysUserService;
    private final SysMenuService sysMenuService;
    private final SysConfigService sysConfigService;
    private final SysAuditLogService sysAuditLogService;
    private final SysAreaCodeService sysAreaCodeService;
    private final SysIpWhitelistService sysIpWhitelistService;
    private final SysNotifyChannelService sysNotifyChannelService;
    private final SysI18nMessageService sysI18nMessageService;
    private final SiteConfigService siteConfigService;
    private final ComplianceConfigService complianceConfigService;

    // ==================== 管理员管理 ====================

    @GetMapping("/users")
    public Result<PageResult<SysUserVO>> pageUsers(@Valid SysUserPageQuery query) {
        return Result.ok(sysUserService.pageUsers(query));
    }

    @AuditLog(module = "系统管理", action = "新增管理员")
    @PreAuthorize("@perm.has('system:user:create')")
    @PostMapping("/users")
    public Result<Long> createUser(@Valid @RequestBody SysUserCreateReq req) {
        return Result.ok(sysUserService.createUser(req));
    }

    @AuditLog(module = "系统管理", action = "修改管理员信息")
    @PreAuthorize("@perm.has('system:user:edit')")
    @PutMapping("/users/{id}")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody SysUserUpdateReq req) {
        sysUserService.updateUser(id, req);
        return Result.ok();
    }

    @AuditLog(module = "系统管理", action = "启禁用管理员")
    @PreAuthorize("@perm.has('system:user:status')")
    @PostMapping("/users/{id}/status")
    public Result<Void> updateUserStatus(@PathVariable Long id, @Valid @RequestBody SysUserStatusReq req) {
        sysUserService.updateUserStatus(id, req);
        return Result.ok();
    }

    @AuditLog(module = "系统管理", action = "重置管理员密码")
    @PreAuthorize("@perm.has('system:user:resetPwd')")
    @PostMapping("/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody SysUserResetPwdReq req) {
        sysUserService.resetPassword(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('system:user:list')")
    @GetMapping("/users/google-auth-switch")
    public Result<Map<String, Boolean>> getGoogleAuthSwitch() {
        return Result.ok(Map.of("enabled", sysUserService.getGoogleAuthSwitch()));
    }

    @AuditLog(module = "系统管理", action = "切换后台谷歌二步登录开关")
    @PreAuthorize("@perm.has('system:user:totp')")
    @PutMapping("/users/google-auth-switch")
    public Result<Void> updateGoogleAuthSwitch(@Valid @RequestBody GoogleAuthSwitchReq req) {
        sysUserService.updateGoogleAuthSwitch(Boolean.TRUE.equals(req.getEnabled()));
        return Result.ok();
    }

    @PreAuthorize("@perm.has('system:user:totp')")
    @PostMapping("/users/{id}/totp/setup")
    public Result<TotpSetupVO> setupUserTotp(@PathVariable Long id) {
        return Result.ok(sysUserService.setupUserTotp(id));
    }

    @AuditLog(module = "系统管理", action = "启用管理员谷歌2FA")
    @PreAuthorize("@perm.has('system:user:totp')")
    @PostMapping("/users/{id}/totp/enable")
    public Result<Void> enableUserTotp(@PathVariable Long id, @Valid @RequestBody TotpCodeReq req) {
        sysUserService.enableUserTotp(id, req.getCode());
        return Result.ok();
    }

    @AuditLog(module = "系统管理", action = "切换管理员谷歌2FA状态")
    @PreAuthorize("@perm.has('system:user:totp')")
    @PutMapping("/users/{id}/totp/status")
    public Result<Void> updateUserTotpStatus(@PathVariable Long id, @Valid @RequestBody TotpStatusReq req) {
        sysUserService.updateUserTotpStatus(id, Boolean.TRUE.equals(req.getEnabled()));
        return Result.ok();
    }

    @AuditLog(module = "系统管理", action = "重置管理员谷歌2FA")
    @PreAuthorize("@perm.has('system:user:totp')")
    @PostMapping("/users/{id}/totp/reset")
    public Result<Void> resetUserTotp(@PathVariable Long id) {
        sysUserService.resetUserTotp(id);
        return Result.ok();
    }

    // ==================== 角色管理 ====================

    @GetMapping("/roles")
    public Result<List<SysRoleVO>> listRoles() {
        return Result.ok(sysUserService.listRoles());
    }

    @AuditLog(module = "系统管理", action = "新增角色")
    @PreAuthorize("@perm.has('system:role:create')")
    @PostMapping("/roles")
    public Result<Long> createRole(@Valid @RequestBody SysRoleCreateReq req) {
        return Result.ok(sysUserService.createRole(req));
    }

    @AuditLog(module = "系统管理", action = "修改角色")
    @PreAuthorize("@perm.has('system:role:edit')")
    @PutMapping("/roles/{id}")
    public Result<Void> updateRole(@PathVariable Long id, @Valid @RequestBody SysRoleUpdateReq req) {
        sysUserService.updateRole(id, req);
        return Result.ok();
    }

    @AuditLog(module = "系统管理", action = "删除角色")
    @PreAuthorize("@perm.has('system:role:delete')")
    @DeleteMapping("/roles/{id}")
    public Result<Void> deleteRole(@PathVariable Long id) {
        sysUserService.deleteRole(id);
        return Result.ok();
    }

    @GetMapping("/roles/{id}/menus")
    public Result<List<Long>> getRoleMenuIds(@PathVariable Long id) {
        return Result.ok(sysUserService.getRoleMenuIds(id));
    }

    @AuditLog(module = "系统管理", action = "分配角色菜单权限")
    @PreAuthorize("@perm.has('system:role:assign')")
    @PutMapping("/roles/{id}/menus")
    public Result<Void> assignRoleMenus(@PathVariable Long id, @Valid @RequestBody SysRoleMenuAssignReq req) {
        sysUserService.assignRoleMenus(id, req);
        return Result.ok();
    }

    // ==================== 菜单管理 ====================

    @GetMapping("/menus/tree")
    public Result<List<SysMenuVO>> getMenuTree() {
        return Result.ok(sysMenuService.getMenuTree());
    }

    @AuditLog(module = "系统管理", action = "新增菜单")
    @PreAuthorize("@perm.has('system:menu:create')")
    @PostMapping("/menus")
    public Result<Long> createMenu(@Valid @RequestBody SysMenuSaveReq req) {
        return Result.ok(sysMenuService.createMenu(req));
    }

    @AuditLog(module = "系统管理", action = "修改菜单")
    @PreAuthorize("@perm.has('system:menu:edit')")
    @PutMapping("/menus/{id}")
    public Result<Void> updateMenu(@PathVariable Long id, @Valid @RequestBody SysMenuSaveReq req) {
        sysMenuService.updateMenu(id, req);
        return Result.ok();
    }

    @AuditLog(module = "系统管理", action = "删除菜单")
    @PreAuthorize("@perm.has('system:menu:delete')")
    @DeleteMapping("/menus/{id}")
    public Result<Void> deleteMenu(@PathVariable Long id) {
        sysMenuService.deleteMenu(id);
        return Result.ok();
    }

    // ==================== 系统参数 ====================

    @PreAuthorize("@perm.has('system:config:list')")
    @GetMapping("/configs")
    public Result<PageResult<SysConfigVO>> pageConfigs(@Valid SysConfigPageQuery query) {
        return Result.ok(sysConfigService.pageConfigs(query));
    }

    @AuditLog(module = "系统管理", action = "新增系统参数")
    @PreAuthorize("@perm.has('system:config:create')")
    @PostMapping("/configs")
    public Result<Long> createConfig(@Valid @RequestBody SysConfigCreateReq req) {
        return Result.ok(sysConfigService.createConfig(req));
    }

    @AuditLog(module = "系统管理", action = "修改系统参数")
    @PreAuthorize("@perm.has('system:config:edit')")
    @PutMapping("/configs/{id}")
    public Result<Void> updateConfig(@PathVariable Long id, @Valid @RequestBody SysConfigUpdateReq req) {
        sysConfigService.updateConfig(id, req);
        return Result.ok();
    }

    // ==================== 操作审计日志 ====================

    @GetMapping("/audit-logs")
    public Result<PageResult<SysAuditLogVO>> pageAuditLogs(@Valid SysAuditLogPageQuery query) {
        return Result.ok(sysAuditLogService.pageAuditLogs(query));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/audit-logs/{id}/diff")
    public Result<AuditLogDiffVO> getAuditLogDiff(@PathVariable Long id) {
        return Result.ok(sysAuditLogService.getDiff(id));
    }

    @AuditLog(module = "系统管理", action = "回滚高危配置快照")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PostMapping("/audit-logs/{id}/rollback")
    public Result<AuditLogRollbackRespVO> rollbackAuditLog(@PathVariable Long id,
                                                           @Valid @RequestBody AuditLogRollbackReq req) {
        return Result.ok(sysAuditLogService.rollback(id, req));
    }

    @AuditLog(module = "系统管理", action = "导出操作审计日志CSV")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/audit-logs/export")
    public void exportAuditLogs(SysAuditLogPageQuery query, HttpServletResponse response) throws IOException {
        sysAuditLogService.exportCsv(query, response);
    }

    // ==================== 安全与海外合规开关（Spec 53） ====================

    @PreAuthorize("@perm.has('system:config:edit') or hasRole('SUPER_ADMIN')")
    @GetMapping("/compliance-config")
    public Result<ComplianceConfigDTO> getComplianceConfig() {
        return Result.ok(complianceConfigService.getConfig());
    }

    @AuditLog(module = "系统管理", action = "更新安全与海外合规开关")
    @PreAuthorize("@perm.has('system:config:edit') or hasRole('SUPER_ADMIN')")
    @PutMapping("/compliance-config")
    public Result<ComplianceConfigDTO> updateComplianceConfig(@RequestBody ComplianceConfigDTO req) {
        return Result.ok(complianceConfigService.updateConfig(req));
    }

    // ==================== 国际区号配置 ====================

    @PreAuthorize("@perm.has('system:areacode:list')")
    @GetMapping("/area-codes")
    public Result<List<SysAreaCodeVO>> listAreaCodes(
            @RequestParam(name = "countryName", required = false) String countryName,
            @RequestParam(name = "dialCode", required = false) String dialCode,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(sysAreaCodeService.listAll(countryName, dialCode, status));
    }

    @AuditLog(module = "系统管理", action = "保存区号配置")
    @PreAuthorize("@perm.has('system:areacode:save')")
    @PostMapping("/area-codes")
    public Result<Long> saveAreaCode(@Valid @RequestBody SysAreaCodeSaveReq req) {
        return Result.ok(sysAreaCodeService.save(req));
    }

    @AuditLog(module = "系统管理", action = "删除区号配置")
    @PreAuthorize("@perm.has('system:areacode:save')")
    @DeleteMapping("/area-codes/{id}")
    public Result<Void> deleteAreaCode(@PathVariable Long id) {
        sysAreaCodeService.delete(id);
        return Result.ok();
    }

    // ==================== IP 白名单配置 ====================

    @PreAuthorize("@perm.has('system:ipwhitelist:list')")
    @GetMapping("/ip-whitelist")
    public Result<List<SysIpWhitelistVO>> listIpWhitelist(
            @RequestParam(name = "ipAddress", required = false) String ipAddress,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(sysIpWhitelistService.listAll(ipAddress, status));
    }

    @AuditLog(module = "系统管理", action = "保存IP白名单")
    @PreAuthorize("@perm.has('system:ipwhitelist:save')")
    @PostMapping("/ip-whitelist")
    public Result<Long> saveIpWhitelist(@Valid @RequestBody SysIpWhitelistSaveReq req) {
        return Result.ok(sysIpWhitelistService.save(req));
    }

    @AuditLog(module = "系统管理", action = "删除IP白名单")
    @PreAuthorize("@perm.has('system:ipwhitelist:save')")
    @DeleteMapping("/ip-whitelist/{id}")
    public Result<Void> deleteIpWhitelist(@PathVariable Long id) {
        sysIpWhitelistService.delete(id);
        return Result.ok();
    }

    // ==================== 消息通道与发送 ====================

    @PreAuthorize("@perm.has('system:notify:list')")
    @GetMapping("/notify-channels")
    public Result<List<SysNotifyChannel>> listNotifyChannels() {
        return Result.ok(sysNotifyChannelService.listAll());
    }

    @AuditLog(module = "系统管理", action = "保存消息通道配置")
    @PreAuthorize("@perm.has('system:notify:save')")
    @PostMapping("/notify-channels")
    public Result<Long> saveNotifyChannel(@Valid @RequestBody NotifyChannelSaveReq req) {
        return Result.ok(sysNotifyChannelService.saveChannel(req));
    }

    @AuditLog(module = "系统管理", action = "测试发送消息")
    @PreAuthorize("@perm.has('system:notify:save')")
    @PostMapping("/notify-channels/test")
    public Result<SysNotifyLog> testNotifyChannel(@Valid @RequestBody NotifyChannelTestReq req) {
        return Result.ok(sysNotifyChannelService.testSend(req));
    }

    @PreAuthorize("@perm.has('system:notify:list')")
    @GetMapping("/notify-logs")
    public Result<PageResult<SysNotifyLog>> pageNotifyLogs(
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "15") long size,
            @RequestParam(name = "channelType", required = false) String channelType,
            @RequestParam(name = "target", required = false) String target) {
        return Result.ok(sysNotifyChannelService.pageLogs(page, size, channelType, target));
    }

    // ==================== 动态多语言词条库 ====================

    @PreAuthorize("@perm.has('system:i18n:list')")
    @GetMapping("/i18n")
    public Result<PageResult<SysI18nMessage>> pageI18nMessages(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "moduleName", required = false) String moduleName,
            @RequestParam(name = "page", required = false) Long page,
            @RequestParam(name = "size", required = false) Long size,
            @RequestParam(name = "pageNo", required = false) Long pageNo,
            @RequestParam(name = "pageSize", required = false) Long pageSize) {
        long actualPage = page != null ? page : (pageNo != null ? pageNo : 1L);
        long actualSize = size != null ? size : (pageSize != null ? pageSize : 15L);
        return Result.ok(sysI18nMessageService.pageMessages(keyword, moduleName, actualPage, actualSize));
    }

    @AuditLog(module = "系统管理", action = "保存动态多语言词条")
    @PreAuthorize("@perm.has('system:i18n:save')")
    @PostMapping("/i18n")
    public Result<Long> saveI18nMessage(@Valid @RequestBody SysI18nMessageSaveReq req) {
        return Result.ok(sysI18nMessageService.save(req));
    }

    @AuditLog(module = "系统管理", action = "删除动态多语言词条")
    @PreAuthorize("@perm.has('system:i18n:save')")
    @DeleteMapping("/i18n/{id}")
    public Result<Void> deleteI18nMessage(@PathVariable Long id) {
        sysI18nMessageService.delete(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('system:i18n:list')")
    @GetMapping("/i18n/export")
    public Result<Map<String, String>> exportI18nMessages(@RequestParam("locale") String locale) {
        return Result.ok(sysI18nMessageService.exportLocaleJson(locale));
    }

    @AuditLog(module = "系统管理", action = "批量导入多语言词条")
    @PreAuthorize("@perm.has('system:i18n:save')")
    @PostMapping("/i18n/import")
    public Result<Map<String, Object>> importI18nMessages(@Valid @RequestBody SysI18nImportReq req) {
        return Result.ok(sysI18nMessageService.importLocaleJson(req));
    }

    // ==================== 白标站点配置中心（Spec 48） ====================

    @PreAuthorize("@perm.has('system:site-config:view')")
    @GetMapping("/site-config")
    public Result<SiteConfigBundleVO> getSiteConfig() {
        return Result.ok(siteConfigService.getSiteConfigBundle());
    }

    @AuditLog(module = "系统管理", action = "更新站点白标配置")
    @PreAuthorize("@perm.has('system:site-config:edit')")
    @PutMapping("/site-config")
    public Result<SiteConfigBundleVO> saveSiteConfig(@RequestBody SiteConfigSaveReq req) {
        return Result.ok(siteConfigService.saveSiteConfigBundle(req));
    }

    @PreAuthorize("@perm.has('system:site-config:view')")
    @GetMapping("/site-config/checklist")
    public Result<SiteSetupChecklistVO> getSiteSetupChecklist() {
        return Result.ok(siteConfigService.getSetupChecklist());
    }
}
