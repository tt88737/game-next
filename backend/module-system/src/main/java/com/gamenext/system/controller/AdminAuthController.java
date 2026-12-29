package com.gamenext.system.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.result.Result;
import com.gamenext.system.dto.*;
import com.gamenext.system.service.SysAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final SysAuthService sysAuthService;

    @AuditLog(module = "认证中心", action = "管理员登录")
    @PostMapping("/login")
    public Result<AdminLoginResp> login(@Valid @RequestBody AdminLoginReq req) {
        return Result.ok(sysAuthService.login(req));
    }

    @AuditLog(module = "认证中心", action = "管理员绑定2FA并登录")
    @PostMapping("/totp/bind-and-login")
    public Result<AdminLoginResp> bindAndLogin(@Valid @RequestBody AdminTotpBindLoginReq req) {
        return Result.ok(sysAuthService.bindAndLogin(req));
    }

    @GetMapping("/menus")
    public Result<List<SysMenuVO>> menus() {
        return Result.ok(sysAuthService.getCurrentUserMenus());
    }

    @GetMapping("/permissions")
    public Result<List<String>> permissions() {
        return Result.ok(sysAuthService.getCurrentUserPermissions());
    }

    @GetMapping("/profile")
    public Result<AdminProfileVO> profile() {
        return Result.ok(sysAuthService.getCurrentProfile());
    }

    @AuditLog(module = "个人中心", action = "修改个人昵称")
    @PutMapping("/profile")
    public Result<AdminProfileVO> updateProfile(@Valid @RequestBody AdminProfileUpdateReq req) {
        return Result.ok(sysAuthService.updateCurrentProfile(req));
    }

    @AuditLog(module = "个人中心", action = "修改登录密码")
    @PutMapping("/password")
    public Result<Void> updatePassword(@Valid @RequestBody AdminPasswordUpdateReq req) {
        sysAuthService.updateCurrentPassword(req);
        return Result.ok();
    }

    @PostMapping("/totp/setup")
    public Result<TotpSetupVO> setupTotp() {
        return Result.ok(sysAuthService.setupCurrentTotp());
    }

    @AuditLog(module = "个人中心", action = "启用本人谷歌2FA")
    @PostMapping("/totp/enable")
    public Result<Void> enableTotp(@Valid @RequestBody TotpCodeReq req) {
        sysAuthService.enableCurrentTotp(req.getCode());
        return Result.ok();
    }

    @AuditLog(module = "个人中心", action = "切换本人谷歌2FA状态")
    @PutMapping("/totp/status")
    public Result<Void> updateTotpStatus(@Valid @RequestBody TotpStatusReq req) {
        sysAuthService.updateCurrentTotpStatus(Boolean.TRUE.equals(req.getEnabled()));
        return Result.ok();
    }
}
