package com.gamenext.member.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.member.dto.BrushMonitorItemVO;
import com.gamenext.member.dto.LargePayoutVO;
import com.gamenext.member.dto.RiskPenaltyCreateReq;
import com.gamenext.member.dto.RiskPenaltyRecordVO;
import com.gamenext.member.service.MemberMonitoringService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/member/monitoring")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMemberMonitoringController {

    private final MemberMonitoringService monitoringService;

    @PreAuthorize("hasRole('ADMIN') and @perm.has('member:monitor:list')")
    @GetMapping("/brush")
    public Result<List<BrushMonitorItemVO>> listBrushSuspects() {
        return Result.ok(monitoringService.listBrushSuspects());
    }

    @PreAuthorize("hasRole('ADMIN') and @perm.has('member:monitor:list')")
    @GetMapping("/payouts")
    public Result<List<LargePayoutVO>> listLargePayouts(
            @RequestParam(name = "minAmount", defaultValue = "500") BigDecimal minAmount) {
        return Result.ok(monitoringService.listLargePayouts(minAmount));
    }

    @PreAuthorize("hasRole('ADMIN') and @perm.has('member:monitor:list')")
    @GetMapping("/penalties")
    public Result<PageResult<RiskPenaltyRecordVO>> pagePenalties(
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "15") long size) {
        return Result.ok(monitoringService.pagePenalties(page, size));
    }

    @AuditLog(module = "会员风控", action = "执行违规处罚")
    @PreAuthorize("hasRole('ADMIN') and @perm.has('member:monitor:save')")
    @PostMapping("/penalties")
    public Result<Long> createPenalty(@Valid @RequestBody RiskPenaltyCreateReq req) {
        return Result.ok(monitoringService.createPenalty(req));
    }
}
