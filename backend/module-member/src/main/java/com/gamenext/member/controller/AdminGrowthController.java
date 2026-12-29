package com.gamenext.member.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.member.dto.*;
import com.gamenext.member.entity.MemberAgentApplication;
import com.gamenext.member.entity.MemberPartnerTier;
import com.gamenext.member.entity.MemberVipConfig;
import com.gamenext.member.service.AgentCenterService;
import com.gamenext.member.service.MemberGrowthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/growth")
@RequiredArgsConstructor
public class AdminGrowthController {

    private final MemberGrowthService growthService;
    private final AgentCenterService agentCenterService;

    @PreAuthorize("@perm.has('growth:rebate:list')")
    @GetMapping("/rebate/records")
    public Result<PageResult<RebateRecordVO>> rebateRecords(@Valid AdminRebateRecordQuery query) {
        return Result.ok(growthService.pageAdminRebateRecords(query));
    }

    @PreAuthorize("@perm.has('growth:vip:list')")
    @GetMapping("/vip/configs")
    public Result<List<MemberVipConfig>> vipConfigs() {
        return Result.ok(growthService.listVipConfigs());
    }

    @AuditLog(module = "会员成长", action = "编辑VIP配置")
    @PreAuthorize("@perm.has('growth:vip:save')")
    @PutMapping("/vip/{level}")
    public Result<Void> updateVipConfig(@PathVariable("level") Integer level,
                                        @Valid @RequestBody VipConfigUpdateReq req) {
        growthService.updateVipConfig(level, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('growth:vip:list')")
    @GetMapping("/vip/logs")
    public Result<PageResult<VipLogVO>> vipLogs(@Valid AdminVipLogQuery query) {
        return Result.ok(growthService.pageAdminVipLogs(query));
    }

    @PreAuthorize("@perm.has('growth:wash:list')")
    @GetMapping("/wash/records")
    public Result<PageResult<WashRecordVO>> washRecords(@Valid AdminWashRecordQuery query) {
        return Result.ok(growthService.pageAdminWashRecords(query));
    }

    @PreAuthorize("@perm.has('growth:rebate:list')")
    @GetMapping("/rebate-configs")
    public Result<List<MemberRebateConfigVO>> rebateConfigs() {
        return Result.ok(growthService.listAdminRebateConfigs());
    }

    @AuditLog(module = "会员成长", action = "编辑返佣比例")
    @PreAuthorize("@perm.has('growth:rebate:save')")
    @PutMapping("/rebate-configs/{id}")
    public Result<Void> updateRebateConfig(@PathVariable("id") Long id,
                                           @Valid @RequestBody RebateConfigUpdateReq req) {
        growthService.updateRebateConfig(id, req);
        return Result.ok();
    }

    // ===================== Spec 45: 代理与合伙人中心 =====================

    @PreAuthorize("@perm.has('growth:agent:list')")
    @GetMapping("/agent-applications")
    public Result<PageResult<MemberAgentApplication>> agentApplications(@Valid AgentApplicationQuery query) {
        return Result.ok(agentCenterService.pageAgentApplications(query));
    }

    @AuditLog(module = "代理与合伙人中心", action = "审核代理申请")
    @PreAuthorize("@perm.has('growth:agent:save')")
    @PostMapping("/agent-applications/{id}/audit")
    public Result<Void> auditAgentApplication(@PathVariable("id") Long id,
                                              @Valid @RequestBody AgentApplicationAuditReq req) {
        agentCenterService.auditAgentApplication(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('growth:agent:list')")
    @GetMapping("/partner-tiers")
    public Result<List<MemberPartnerTier>> partnerTiers() {
        return Result.ok(agentCenterService.listPartnerTiers());
    }

    @AuditLog(module = "代理与合伙人中心", action = "保存合伙人阶梯")
    @PreAuthorize("@perm.has('growth:agent:save')")
    @PostMapping("/partner-tiers")
    public Result<Long> savePartnerTier(@Valid @RequestBody PartnerTierSaveReq req) {
        return Result.ok(agentCenterService.savePartnerTier(req));
    }

    @AuditLog(module = "代理与合伙人中心", action = "删除合伙人阶梯")
    @PreAuthorize("@perm.has('growth:agent:save')")
    @DeleteMapping("/partner-tiers/{id}")
    public Result<Void> deletePartnerTier(@PathVariable("id") Long id) {
        agentCenterService.deletePartnerTier(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('growth:agent:list')")
    @GetMapping("/profit-rebates")
    public Result<PageResult<ProfitRebateRecordVO>> profitRebates(@Valid ProfitRebateQuery query) {
        return Result.ok(agentCenterService.pageProfitRebates(query));
    }

    @AuditLog(module = "代理与合伙人中心", action = "代理净负盈利返佣结算")
    @PreAuthorize("@perm.has('growth:agent:save')")
    @PostMapping("/profit-rebates/settle")
    public Result<ProfitRebateSettleResp> settleProfitRebates(@Valid @RequestBody ProfitRebateSettleReq req) {
        return Result.ok(agentCenterService.settleProfitRebates(req));
    }

    @PreAuthorize("@perm.has('growth:agent:list')")
    @GetMapping("/direct-query")
    public Result<AgentDirectQueryVO> directQuery(
            @RequestParam(name = "account", required = false) String account,
            @RequestParam(name = "userId", required = false) Long userId) {
        return Result.ok(agentCenterService.directQuery(account, userId));
    }
}
