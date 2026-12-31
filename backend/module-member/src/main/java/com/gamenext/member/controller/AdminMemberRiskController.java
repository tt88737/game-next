package com.gamenext.member.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.member.dto.MemberBlacklistCreateReq;
import com.gamenext.member.dto.MemberBlacklistVO;
import com.gamenext.member.dto.MemberLoginLogVO;
import com.gamenext.member.dto.SameDeviceBatchActionReq;
import com.gamenext.member.dto.SameDeviceSummaryVO;
import com.gamenext.member.dto.SameIpSummaryVO;
import com.gamenext.member.service.MemberRiskService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/member/risk")
@RequiredArgsConstructor
public class AdminMemberRiskController {

    private final MemberRiskService memberRiskService;

    @PreAuthorize("@perm.has('member:risk:list')")
    @GetMapping("/login-logs")
    public Result<PageResult<MemberLoginLogVO>> pageLoginLogs(
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "ip", required = false) String ip,
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "15") long size) {
        return Result.ok(memberRiskService.pageLoginLogs(username, ip, page, size));
    }

    @PreAuthorize("@perm.has('member:risk:list')")
    @GetMapping("/same-ip")
    public Result<List<SameIpSummaryVO>> listSameIpAccounts() {
        return Result.ok(memberRiskService.listSameIpAccounts());
    }

    @PreAuthorize("@perm.has('member:risk:list')")
    @GetMapping("/same-device")
    public Result<List<SameDeviceSummaryVO>> listSameDeviceAccounts() {
        return Result.ok(memberRiskService.listSameDeviceAccounts());
    }

    @AuditLog(module = "会员风控", action = "批量处置同设备账号")
    @PreAuthorize("@perm.has('member:risk:save')")
    @PostMapping("/same-device/batch-action")
    public Result<BatchActionResultVO> batchSameDeviceAction(@Valid @RequestBody SameDeviceBatchActionReq req) {
        return Result.ok(memberRiskService.batchSameDeviceAction(req));
    }

    @PreAuthorize("@perm.has('member:risk:list')")
    @GetMapping("/blacklist")
    public Result<List<MemberBlacklistVO>> listBlacklist(
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "blockType", required = false) String blockType) {
        return Result.ok(memberRiskService.listBlacklist(username, blockType));
    }

    @AuditLog(module = "会员风控", action = "导出风控黑名单CSV")
    @PreAuthorize("@perm.has('member:risk:list')")
    @GetMapping("/blacklist/export")
    public void exportBlacklist(
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "blockType", required = false) String blockType,
            HttpServletResponse response) throws IOException {
        memberRiskService.exportBlacklistCsv(username, blockType, response);
    }

    @AuditLog(module = "会员风控", action = "新增风控黑名单")
    @PreAuthorize("@perm.has('member:risk:save')")
    @PostMapping("/blacklist")
    public Result<Long> addBlacklist(@Valid @RequestBody MemberBlacklistCreateReq req) {
        return Result.ok(memberRiskService.addBlacklist(req));
    }

    @AuditLog(module = "会员风控", action = "移除风控黑名单")
    @PreAuthorize("@perm.has('member:risk:save')")
    @DeleteMapping("/blacklist/{id}")
    public Result<Void> removeBlacklist(@PathVariable Long id) {
        memberRiskService.removeBlacklist(id);
        return Result.ok();
    }
}
