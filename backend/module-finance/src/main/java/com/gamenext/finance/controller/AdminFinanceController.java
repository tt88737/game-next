package com.gamenext.finance.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.finance.dto.*;
import com.gamenext.finance.entity.FinanceDiscountGiftRecord;
import com.gamenext.finance.gateway.LegacyPaymentProfile;
import com.gamenext.finance.gateway.LegacyPaymentProfileRegistry;
import com.gamenext.finance.service.AdminDiscountGiftService;
import com.gamenext.finance.service.FinanceGatewayNotifyService;
import com.gamenext.finance.service.FinancePayChannelService;
import com.gamenext.finance.service.FinanceRechargeService;
import com.gamenext.finance.service.FinanceWalletService;
import com.gamenext.finance.service.FinanceWithdrawService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/finance")
@RequiredArgsConstructor
public class AdminFinanceController {

    private final FinanceWalletService walletService;
    private final FinanceRechargeService rechargeService;
    private final FinanceWithdrawService withdrawService;
    private final FinancePayChannelService payChannelService;
    private final FinanceGatewayNotifyService notifyService;
    private final AdminDiscountGiftService discountGiftService;
    private final LegacyPaymentProfileRegistry legacyPaymentProfileRegistry;

    @AuditLog(module = "财务管理", action = "人工调账")
    @PreAuthorize("@perm.has('finance:wallet:adjust')")
    @PostMapping("/manual-adjust")
    public Result<Void> manualAdjust(@Valid @RequestBody ManualAdjustReq req) {
        walletService.manualAdjust(req);
        return Result.ok();
    }

    @AuditLog(module = "财务管理", action = "调整会员打码量")
    @PreAuthorize("@perm.has('finance:wallet:adjust')")
    @PostMapping("/turnover/adjust")
    public Result<Void> adjustTurnover(@Valid @RequestBody TurnoverAdjustReq req) {
        walletService.adjustTurnover(req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('finance:recharge:list')")
    @GetMapping("/recharge/page")
    public Result<PageResult<RechargeOrderVO>> rechargePage(@Valid RechargePageQuery query) {
        return Result.ok(rechargeService.pageAdminOrders(query));
    }

    @AuditLog(module = "财务管理", action = "导出充值订单CSV")
    @PreAuthorize("@perm.has('finance:recharge:list')")
    @GetMapping("/recharge/export")
    public void exportRecharge(RechargePageQuery query, HttpServletResponse response) throws IOException {
        rechargeService.exportRechargeCsv(query, response);
    }

    @AuditLog(module = "财务管理", action = "批量审核充值订单")
    @PreAuthorize("@perm.has('finance:recharge:audit')")
    @PostMapping("/recharge/batch-action")
    public Result<BatchActionResultVO> batchRechargeAction(@Valid @RequestBody RechargeBatchActionReq req) {
        return Result.ok(rechargeService.batchAction(req));
    }

    @AuditLog(module = "财务管理", action = "审核通过充值订单")
    @PreAuthorize("@perm.has('finance:recharge:audit')")
    @PostMapping("/recharge/{id}/approve")
    public Result<Void> approveRecharge(@PathVariable("id") Long id,
                                        @RequestBody(required = false) AuditActionReq req) {
        rechargeService.approve(id, req);
        return Result.ok();
    }

    @AuditLog(module = "财务管理", action = "驳回充值订单")
    @PreAuthorize("@perm.has('finance:recharge:audit')")
    @PostMapping("/recharge/{id}/reject")
    public Result<Void> rejectRecharge(@PathVariable("id") Long id,
                                       @RequestBody(required = false) AuditActionReq req) {
        rechargeService.reject(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('finance:withdraw:list')")
    @GetMapping("/withdraw/page")
    public Result<PageResult<WithdrawOrderVO>> withdrawPage(@Valid WithdrawPageQuery query) {
        return Result.ok(withdrawService.pageAdminOrders(query));
    }

    @AuditLog(module = "财务管理", action = "导出提现订单CSV")
    @PreAuthorize("@perm.has('finance:withdraw:list')")
    @GetMapping("/withdraw/export")
    public void exportWithdraw(WithdrawPageQuery query, HttpServletResponse response) throws IOException {
        withdrawService.exportWithdrawCsv(query, response);
    }

    @AuditLog(module = "财务管理", action = "批量处置提现订单")
    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @PostMapping("/withdraw/batch-action")
    public Result<BatchActionResultVO> batchWithdrawAction(@Valid @RequestBody WithdrawBatchActionReq req) {
        return Result.ok(withdrawService.batchAction(req));
    }

    @AuditLog(module = "财务管理", action = "审核通过提现订单")
    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @PostMapping("/withdraw/{id}/approve")
    public Result<Void> approveWithdraw(@PathVariable("id") Long id,
                                        @RequestBody(required = false) AuditActionReq req) {
        withdrawService.approve(id, req);
        return Result.ok();
    }

    @AuditLog(module = "财务管理", action = "驳回提现订单")
    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @PostMapping("/withdraw/{id}/reject")
    public Result<Void> rejectWithdraw(@PathVariable("id") Long id,
                                       @RequestBody(required = false) AuditActionReq req) {
        withdrawService.reject(id, req);
        return Result.ok();
    }

    @AuditLog(module = "财务管理", action = "锁定提现订单")
    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @PostMapping("/withdraws/{id}/lock")
    public Result<Void> lockWithdraw(@PathVariable("id") Long id) {
        withdrawService.lockOrder(id);
        return Result.ok();
    }

    @AuditLog(module = "财务管理", action = "解锁提现订单")
    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @PostMapping("/withdraws/{id}/unlock")
    public Result<Void> unlockWithdraw(@PathVariable("id") Long id) {
        withdrawService.unlockOrder(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @GetMapping("/withdraws/auto-config")
    public Result<AutoWithdrawConfigVO> getAutoWithdrawConfig() {
        return Result.ok(withdrawService.getAutoWithdrawConfig());
    }

    @AuditLog(module = "财务管理", action = "更新自动出款规则")
    @PreAuthorize("@perm.has('finance:withdraw:audit')")
    @PutMapping("/withdraws/auto-config")
    public Result<Void> updateAutoWithdrawConfig(@Valid @RequestBody AutoWithdrawConfigReq req) {
        withdrawService.updateAutoWithdrawConfig(req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('finance:ledger:list')")
    @GetMapping("/ledger/page")
    public Result<PageResult<WalletLedgerVO>> ledgerPage(@Valid LedgerPageQuery query) {
        return Result.ok(walletService.pageAdminLedgers(query));
    }

    @AuditLog(module = "财务管理", action = "导出账变流水CSV")
    @PreAuthorize("@perm.has('finance:ledger:list')")
    @GetMapping("/ledger/export")
    public void exportLedger(LedgerPageQuery query, HttpServletResponse response) throws IOException {
        walletService.exportLedgerCsv(query, response);
    }

    @PreAuthorize("@perm.has('finance:channel:list')")
    @GetMapping("/channels")
    public Result<List<FinancePayChannelVO>> listChannels() {
        return Result.ok(payChannelService.listAdminChannels());
    }

    @PreAuthorize("@perm.has('finance:channel:list')")
    @GetMapping("/payment-profiles")
    public Result<List<LegacyPaymentProfile>> listPaymentProfiles() {
        return Result.ok(legacyPaymentProfileRegistry.listAll());
    }

    @AuditLog(module = "财务管理", action = "新增支付通道")
    @PreAuthorize("@perm.has('finance:channel:save')")
    @PostMapping("/channels")
    public Result<Long> createChannel(@Valid @RequestBody PayChannelSaveReq req) {
        return Result.ok(payChannelService.createChannel(req));
    }

    @AuditLog(module = "财务管理", action = "编辑支付通道")
    @PreAuthorize("@perm.has('finance:channel:save')")
    @PutMapping("/channels/{id}")
    public Result<Void> updateChannel(@PathVariable("id") Long id,
                                      @Valid @RequestBody PayChannelSaveReq req) {
        payChannelService.updateChannel(id, req);
        return Result.ok();
    }

    @AuditLog(module = "财务管理", action = "重置支付通道熔断")
    @PreAuthorize("@perm.has('finance:channel:save')")
    @PostMapping("/channels/{id}/reset-circuit")
    public Result<Void> resetChannelCircuit(@PathVariable("id") Long id) {
        payChannelService.resetCircuit(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('finance:channel:list')")
    @GetMapping("/channels/circuit-config")
    public Result<ChannelCircuitConfigDTO> getChannelCircuitConfig() {
        return Result.ok(payChannelService.getCircuitConfig());
    }

    @AuditLog(module = "财务管理", action = "更新支付通道1h熔断配置")
    @PreAuthorize("@perm.has('finance:channel:save')")
    @PutMapping("/channels/circuit-config")
    public Result<ChannelCircuitConfigDTO> updateChannelCircuitConfig(@Valid @RequestBody ChannelCircuitConfigDTO req) {
        return Result.ok(payChannelService.updateCircuitConfig(req));
    }

    @PreAuthorize("@perm.has('finance:notify:list')")
    @GetMapping("/notify-logs")
    public Result<PageResult<FinanceGatewayNotifyLogVO>> notifyLogs(@Valid NotifyLogPageQuery query) {
        return Result.ok(notifyService.pageNotifyLogs(query));
    }

    // ==================== Spec 32：批量优惠发放与赠送台账 ====================

    @PreAuthorize("@perm.has('finance:discount:list')")
    @GetMapping("/discounts")
    public Result<PageResult<FinanceDiscountGiftRecord>> listDiscounts(@Valid DiscountGiftPageQuery query) {
        return Result.ok(discountGiftService.pageDiscounts(query));
    }

    @AuditLog(module = "财务管理", action = "批量发放优惠")
    @PreAuthorize("@perm.has('finance:discount:grant')")
    @PostMapping("/discounts/batch-grant")
    public Result<BatchGrantDiscountResp> batchGrantDiscounts(@Valid @RequestBody BatchGrantDiscountReq req) {
        return Result.ok(discountGiftService.batchGrant(req));
    }
}
