package com.gamenext.member.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.member.dto.AdminBankCardVO;
import com.gamenext.member.dto.AdminSubordinateVO;
import com.gamenext.member.dto.KycAuditReq;
import com.gamenext.member.dto.KycSubmissionVO;
import com.gamenext.member.dto.MemberBatchActionReq;
import com.gamenext.member.dto.MemberGroupAssignReq;
import com.gamenext.member.dto.MemberGroupSaveReq;
import com.gamenext.member.dto.MemberPageQuery;
import com.gamenext.member.dto.MemberProfileVO;
import com.gamenext.member.dto.MemberResetPasswordReq;
import com.gamenext.member.dto.MemberReturnVisitCreateReq;
import com.gamenext.member.dto.MemberStatusUpdateReq;
import com.gamenext.member.dto.MemberTestFlagReq;
import com.gamenext.member.dto.WakeupBatchReq;
import com.gamenext.member.dto.WakeupBatchResp;
import com.gamenext.member.dto.WakeupRadarItemVO;
import com.gamenext.member.entity.MemberGroup;
import com.gamenext.member.entity.MemberReturnVisit;
import com.gamenext.member.service.MemberComplianceService;
import com.gamenext.member.service.MemberGroupVisitService;
import com.gamenext.member.service.MemberService;
import com.gamenext.member.service.MemberWakeupService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/member")
@RequiredArgsConstructor
public class AdminMemberController {

    private final MemberService memberService;
    private final MemberGroupVisitService memberGroupVisitService;
    private final MemberWakeupService memberWakeupService;
    private final MemberComplianceService memberComplianceService;

    @PreAuthorize("@perm.has('member:user:list')")
    @GetMapping("/page")
    public Result<PageResult<MemberProfileVO>> page(@Valid MemberPageQuery query) {
        return Result.ok(memberService.pageMembers(query));
    }

    @AuditLog(module = "会员管理", action = "导出会员列表CSV")
    @PreAuthorize("@perm.has('member:user:list')")
    @GetMapping("/export")
    public void exportMembers(MemberPageQuery query, HttpServletResponse response) throws IOException {
        memberService.exportMembersCsv(query, response);
    }

    @AuditLog(module = "会员管理", action = "批量操作会员")
    @PreAuthorize("@perm.has('member:user:edit')")
    @PostMapping("/batch-action")
    public Result<BatchActionResultVO> batchAction(@Valid @RequestBody MemberBatchActionReq req) {
        return Result.ok(memberService.batchMemberAction(req));
    }

    @AuditLog(module = "会员管理", action = "切换测试账号标记")
    @PreAuthorize("@perm.has('member:test:flag')")
    @PostMapping("/users/{id}/test-flag")
    public Result<Void> updateTestFlag(@PathVariable Long id, @Valid @RequestBody MemberTestFlagReq req) {
        memberService.updateTestFlag(id, req.getIsTest());
        return Result.ok();
    }

    @AuditLog(module = "会员管理", action = "修改会员状态")
    @PreAuthorize("@perm.has('member:user:edit')")
    @PutMapping("/users/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody MemberStatusUpdateReq req) {
        memberService.updateMemberStatus(id, req.getStatus());
        return Result.ok();
    }

    @AuditLog(module = "会员管理", action = "重置会员密码")
    @PreAuthorize("@perm.has('member:user:edit')")
    @PostMapping("/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody MemberResetPasswordReq req) {
        memberService.resetMemberPassword(id, req.getNewPassword());
        return Result.ok();
    }

    @AuditLog(module = "会员管理", action = "重置会员2FA")
    @PreAuthorize("@perm.has('member:user:reset-totp')")
    @PostMapping("/users/{id}/reset-totp")
    public Result<Void> resetTotp(@PathVariable Long id) {
        memberService.resetTotp(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('member:user:list')")
    @GetMapping("/users/{id}/bank-cards")
    public Result<List<AdminBankCardVO>> listUserBankCards(@PathVariable Long id) {
        return Result.ok(memberService.listAdminBankCards(id));
    }

    @AuditLog(module = "会员管理", action = "解绑会员提现账户")
    @PreAuthorize("@perm.has('member:risk:save') or @perm.has('member:user:list')")
    @DeleteMapping("/users/{id}/bank-cards/{cardId}")
    public Result<Void> unbindUserBankCard(@PathVariable Long id, @PathVariable Long cardId) {
        memberService.unbindAdminBankCard(id, cardId);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('member:user:list')")
    @GetMapping("/users/{id}/subordinates")
    public Result<List<AdminSubordinateVO>> listUserSubordinates(@PathVariable Long id) {
        return Result.ok(memberService.listAdminSubordinates(id));
    }

    // ==================== 会员分组与回访 ====================

    @PreAuthorize("@perm.has('member:group:list')")
    @GetMapping("/groups")
    public Result<List<MemberGroup>> listGroups() {
        return Result.ok(memberGroupVisitService.listGroups());
    }

    @AuditLog(module = "会员管理", action = "保存会员分组")
    @PreAuthorize("@perm.has('member:group:save')")
    @PostMapping("/groups")
    public Result<Long> saveGroup(@Valid @RequestBody MemberGroupSaveReq req) {
        return Result.ok(memberGroupVisitService.saveGroup(req));
    }

    @AuditLog(module = "会员管理", action = "删除会员分组")
    @PreAuthorize("@perm.has('member:group:save')")
    @DeleteMapping("/groups/{id}")
    public Result<Void> deleteGroup(@PathVariable Long id) {
        memberGroupVisitService.deleteGroup(id);
        return Result.ok();
    }

    @AuditLog(module = "会员管理", action = "调整会员分组")
    @PreAuthorize("@perm.has('member:group:save')")
    @PutMapping("/users/{id}/group")
    public Result<Void> assignUserGroup(@PathVariable Long id, @Valid @RequestBody MemberGroupAssignReq req) {
        memberGroupVisitService.assignMemberGroup(id, req.getGroupId());
        return Result.ok();
    }

    @PreAuthorize("@perm.has('member:group:list')")
    @GetMapping("/visits")
    public Result<PageResult<MemberReturnVisit>> pageVisits(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long size,
            @RequestParam(required = false) Long pageNo,
            @RequestParam(required = false) Long pageSize) {
        long actualPage = page != null ? page : (pageNo != null ? pageNo : 1L);
        long actualSize = size != null ? size : (pageSize != null ? pageSize : 15L);
        return Result.ok(memberGroupVisitService.pageVisits(username, actualPage, actualSize));
    }

    @AuditLog(module = "会员管理", action = "登记会员回访")
    @PreAuthorize("@perm.has('member:group:save')")
    @PostMapping("/visits")
    public Result<Long> createVisit(@Valid @RequestBody MemberReturnVisitCreateReq req) {
        return Result.ok(memberGroupVisitService.createVisit(req));
    }

    // ==================== 沉默会员唤醒雷达与批量唤醒 ====================

    @PreAuthorize("@perm.has('member:group:list')")
    @GetMapping("/wakeup-radar")
    public Result<PageResult<WakeupRadarItemVO>> wakeupRadar(
            @RequestParam(defaultValue = "7") Integer inactiveDays,
            @RequestParam(required = false) Boolean onlyNeverRecharged,
            @RequestParam(required = false) BigDecimal minHistoryRecharge,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long size,
            @RequestParam(required = false) Long pageNo,
            @RequestParam(required = false) Long pageSize) {
        long actualPage = page != null ? page : (pageNo != null ? pageNo : 1L);
        long actualSize = size != null ? size : (pageSize != null ? pageSize : 15L);
        return Result.ok(memberWakeupService.pageWakeupRadar(
                inactiveDays, onlyNeverRecharged, minHistoryRecharge, actualPage, actualSize));
    }

    @AuditLog(module = "会员管理", action = "批量唤醒沉默会员")
    @PreAuthorize("@perm.has('member:group:save')")
    @PostMapping("/wakeup-batch")
    public Result<WakeupBatchResp> wakeupBatch(@Valid @RequestBody WakeupBatchReq req) {
        return Result.ok(memberWakeupService.wakeupBatch(req));
    }

    // ==================== KYC 实名认证审核（Spec 53） ====================

    @PreAuthorize("@perm.has('member:kyc:list') or hasRole('SUPER_ADMIN')")
    @GetMapping("/kyc/page")
    public Result<PageResult<KycSubmissionVO>> pageKyc(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Long size,
            @RequestParam(required = false) Long pageNo,
            @RequestParam(required = false) Long pageSize) {
        long actualPage = page != null ? page : (pageNo != null ? pageNo : 1L);
        long actualSize = size != null ? size : (pageSize != null ? pageSize : 15L);
        return Result.ok(memberComplianceService.pageAdminKyc(status, userId, keyword, actualPage, actualSize));
    }

    @PreAuthorize("@perm.has('member:kyc:list') or hasRole('SUPER_ADMIN')")
    @GetMapping("/kyc/file")
    public ResponseEntity<Resource> readKycFile(@RequestParam("path") String path) {
        return memberComplianceService.readKycFile(path, true);
    }

    @AuditLog(module = "会员管理", action = "审核KYC实名认证")
    @PreAuthorize("@perm.has('member:kyc:audit') or hasRole('SUPER_ADMIN')")
    @PostMapping("/kyc/{id}/audit")
    public Result<Void> auditKyc(@PathVariable Long id, @Valid @RequestBody KycAuditReq req) {
        memberComplianceService.auditKyc(id, req);
        return Result.ok();
    }
}
