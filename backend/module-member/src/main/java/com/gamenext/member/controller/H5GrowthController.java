package com.gamenext.member.controller;

import com.gamenext.common.api.AgentGiftCodeApi;
import com.gamenext.common.api.AgentGiftCodeDTO;
import com.gamenext.common.api.SharePosterDTO;
import com.gamenext.common.api.SharePosterQueryApi;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.*;
import com.gamenext.member.entity.MemberAgentApplication;
import com.gamenext.member.entity.MemberVipRewardRecord;
import com.gamenext.member.service.AgentCenterService;
import com.gamenext.member.service.MemberGrowthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/h5/growth")
@RequiredArgsConstructor
public class H5GrowthController {

    private final MemberGrowthService growthService;
    private final AgentCenterService agentCenterService;
    private final SharePosterQueryApi sharePosterQueryApi;
    private final AgentGiftCodeApi agentGiftCodeApi;

    @GetMapping("/promotion/overview")
    public Result<PromotionOverviewVO> promotionOverview() {
        return Result.ok(growthService.getPromotionOverview());
    }

    @GetMapping("/promotion/team")
    public Result<PageResult<TeamMemberVO>> promotionTeam(@Valid TeamPageQuery query) {
        return Result.ok(growthService.pageTeamMembers(query));
    }

    @GetMapping("/team/subordinates")
    public Result<SubordinatePageVO> teamSubordinates(
            @RequestParam(name = "level", required = false) Integer level,
            @RequestParam(name = "onlyUnrecharged", required = false) Boolean onlyUnrecharged,
            @RequestParam(name = "filter", required = false) String filter,
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "10") long size) {
        return Result.ok(growthService.getSubordinates(level, page, size, onlyUnrecharged, filter));
    }

    @GetMapping("/posters")
    public Result<List<SharePosterDTO>> listPosters() {
        return Result.ok(sharePosterQueryApi.listEnabledPosters());
    }

    @PostMapping("/promotion/claim-rebate")
    public Result<ClaimResultVO> claimRebate() {
        return Result.ok(growthService.claimRebate());
    }

    @GetMapping("/vip/overview")
    public Result<VipOverviewVO> vipOverview() {
        return Result.ok(growthService.getVipOverview());
    }

    @PostMapping("/vip/claim-reward")
    public Result<ClaimResultVO> claimVipReward(@Valid @RequestBody VipClaimRewardReq req) {
        return Result.ok(growthService.claimVipReward(req));
    }

    @GetMapping("/wash/info")
    public Result<WashInfoVO> washInfo() {
        return Result.ok(growthService.getWashInfo());
    }

    @PostMapping("/wash/claim")
    public Result<ClaimResultVO> claimWash() {
        return Result.ok(growthService.claimWash());
    }

    @GetMapping("/gift-codes")
    public Result<List<AgentGiftCodeDTO>> listAgentGiftCodes() {
        return Result.ok(agentGiftCodeApi.listAgentGiftCodes(SecurityUtils.getCurrentUserId()));
    }

    @PostMapping("/gift-codes")
    public Result<AgentGiftCodeDTO> createAgentGiftCode(@Valid @RequestBody AgentGiftCodeCreateReq req) {
        return Result.ok(agentGiftCodeApi.createAgentGiftCode(
                SecurityUtils.getCurrentUserId(), req.getTotalAmount(), req.getMaxCount()));
    }

    @GetMapping("/vip/records")
    public Result<PageResult<MemberVipRewardRecord>> vipRecords(
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "10") long size) {
        return Result.ok(growthService.pageH5VipRewardRecords(page, size));
    }

    @GetMapping("/wash/records")
    public Result<PageResult<WashRecordVO>> washRecords(
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "10") long size) {
        return Result.ok(growthService.pageH5WashRecords(page, size));
    }

    @GetMapping("/rebate/records")
    public Result<PageResult<RebateRecordVO>> rebateRecords(
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "10") long size) {
        return Result.ok(growthService.pageH5RebateRecords(page, size));
    }

    // ===================== Spec 45: 高级代理申请与合伙人进度 =====================

    @PostMapping("/agent-apply")
    public Result<MemberAgentApplication> applyAgent(@Valid @RequestBody AgentApplyReq req) {
        return Result.ok(agentCenterService.submitAgentApplication(req));
    }

    @GetMapping("/partner-progress")
    public Result<PartnerProgressVO> partnerProgress() {
        return Result.ok(agentCenterService.getPartnerProgress());
    }
}
