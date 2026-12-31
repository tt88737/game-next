package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.BankCardSnapshotDTO;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.finance.dto.AuditActionReq;
import com.gamenext.finance.dto.AutoWithdrawConfigReq;
import com.gamenext.finance.dto.AutoWithdrawConfigVO;
import com.gamenext.finance.dto.WithdrawBatchActionReq;
import com.gamenext.finance.dto.WithdrawCreateReq;
import com.gamenext.finance.dto.WithdrawOrderVO;
import com.gamenext.finance.dto.WithdrawPageQuery;
import com.gamenext.finance.entity.FinanceGatewayNotifyLog;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.entity.FinanceWithdrawOrder;
import com.gamenext.finance.gateway.PaymentGatewayAdapter;
import com.gamenext.finance.gateway.PaymentGatewayRouter;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutRequest;
import com.gamenext.finance.gateway.model.GatewayPayoutResult;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import com.gamenext.finance.mapper.FinanceWithdrawOrderMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FinanceWithdrawService {

    public static final String BIZ_WITHDRAW_FREEZE = "WITHDRAW_FREEZE";
    public static final String BIZ_WITHDRAW_REJECT_REFUND = "WITHDRAW_REJECT_REFUND";
    private static final BigDecimal MAX_WITHDRAW_FEE_RATE = new BigDecimal("0.5");

    private final FinanceWithdrawOrderMapper withdrawOrderMapper;
    private final FinanceWalletMapper walletMapper;
    private final FinanceLedgerHelper ledgerHelper;
    private final FinancePayChannelService payChannelService;
    private final PaymentGatewayRouter paymentGatewayRouter;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysConfigMutationApi sysConfigMutationApi;
    private final PlatformTransactionManager transactionManager;
    private final ObjectMapper objectMapper;

    @Transactional(rollbackFor = Exception.class)
    public WithdrawOrderVO createOrder(WithdrawCreateReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.getRequiredActiveMember(userId);
        memberQueryApi.checkNotBlacklisted(userId, "WITHDRAW", "您的账户提现功能已被风控限制，请联系客服");
        memberQueryApi.checkWithdrawKycAllowed(userId);
        BankCardSnapshotDTO bankCard = memberQueryApi.getOwnedBankCard(userId, req.getBankCardId());
        assertWithdrawAccountTypeEnabled(bankCard == null ? null : bankCard.getAccountType());

        FinanceWallet wallet = walletMapper.selectById(userId);
        if (wallet == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        if (wallet.getRequiredTurnover() != null && wallet.getRequiredTurnover().compareTo(BigDecimal.ZERO) > 0) {
            throw new BizException(ErrorCode.TURNOVER_NOT_MET);
        }

        BigDecimal minWithdraw = sysConfigQueryApi.getDecimal("min_withdraw_amount", new BigDecimal("100"));
        if (minWithdraw == null || minWithdraw.compareTo(BigDecimal.ZERO) < 0) {
            minWithdraw = new BigDecimal("100");
        }
        BigDecimal amount = req.getAmount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(minWithdraw) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "单笔提现金额不能低于最低提现金额 " + minWithdraw.stripTrailingZeros().toPlainString());
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int frozen = walletMapper.freezeForWithdraw(userId, amount, now);
        if (frozen != 1) {
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE);
        }

        BigDecimal feeRate = sysConfigQueryApi.getDecimal("withdraw_fee_rate", BigDecimal.ZERO);
        if (feeRate == null
                || feeRate.compareTo(BigDecimal.ZERO) < 0
                || feeRate.compareTo(MAX_WITHDRAW_FEE_RATE) >= 0) {
            feeRate = BigDecimal.ZERO;
        }
        BigDecimal feeAmount = amount.multiply(feeRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal actualAmount = amount.subtract(feeAmount).setScale(4, RoundingMode.HALF_UP);

        String orderNo = FinanceNoGenerator.nextNo("WDR");
        String userRemark = req.getRemark() == null ? "" : req.getRemark().trim();
        boolean autoEligible = isEligibleForAutoWithdraw(userId, amount);

        FinanceWithdrawOrder order = new FinanceWithdrawOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setBankCardId(bankCard.getId());
        order.setBankSnapshotJson(toJson(bankCard));
        order.setAmount(amount);
        order.setFeeAmount(feeAmount);
        order.setActualAmount(actualAmount);
        order.setPayoutStatus("NONE");
        order.setPayoutErrorMsg("");
        order.setCreateTime(now);

        if (autoEligible) {
            FinancePayChannel payoutChannel = payChannelService.findDefaultWithdrawGatewayChannel();
            if (payoutChannel != null && paymentGatewayRouter.isOnlineGateway(payoutChannel)) {
                order.setStatus(FinanceWithdrawOrder.STATUS_PAYING);
                order.setChannelId(payoutChannel.getId());
                order.setChannelCode(payoutChannel.getChannelCode());
                order.setPayoutStatus("PROCESSING");
                order.setAuditBy("SYSTEM_AUTO");
                order.setAuditTime(now);
                order.setRemark(StringUtils.hasText(userRemark) ? userRemark + " | 自动代付" : "自动代付");
                withdrawOrderMapper.insert(order);

                ledgerHelper.appendLedgerAfterBalanceUpdate(
                        userId, BIZ_WITHDRAW_FREEZE, orderNo, amount.negate(), "自动代付冻结", now);
                submitPayoutInternal(order, payoutChannel, now);
            } else {
                order.setStatus(FinanceWithdrawOrder.STATUS_APPROVED);
                order.setAuditBy("SYSTEM_AUTO");
                order.setAuditTime(now);
                order.setRemark(StringUtils.hasText(userRemark) ? userRemark + " | 自动出款" : "自动出款");
                withdrawOrderMapper.insert(order);

                int walletUpdated = walletMapper.confirmFrozenWithdraw(userId, amount, now);
                if (walletUpdated != 1) {
                    throw new BizException(ErrorCode.BIZ_ERROR, "自动出款冻结余额核销失败");
                }
                ledgerHelper.appendLedgerAfterBalanceUpdate(
                        userId, BIZ_WITHDRAW_FREEZE, orderNo, amount.negate(), "自动出款", now);
            }
        } else {
            order.setStatus(FinanceWithdrawOrder.STATUS_PENDING);
            order.setRemark(userRemark);
            withdrawOrderMapper.insert(order);

            ledgerHelper.appendLedgerAfterBalanceUpdate(
                    userId, BIZ_WITHDRAW_FREEZE, orderNo, amount.negate(), "发起提现冻结", now);
        }

        FinanceWithdrawOrder latest = withdrawOrderMapper.selectById(order.getId());
        return toVO(latest != null ? latest : order, null);
    }

    private boolean isEligibleForAutoWithdraw(Long userId, BigDecimal amount) {
        boolean enabled = "true".equalsIgnoreCase(sysConfigQueryApi.getString("auto_withdraw_enabled", "false"));
        if (!enabled) {
            return false;
        }
        BigDecimal maxAmount = sysConfigQueryApi.getDecimal("auto_withdraw_max_amount", new BigDecimal("100.00"));
        if (maxAmount == null || amount.compareTo(maxAmount) > 0) {
            return false;
        }
        return !memberQueryApi.isBlacklisted(userId, "BETTING")
                && !memberQueryApi.isBlacklisted(userId, "ACTIVITY")
                && !memberQueryApi.isBlacklisted(userId, "WITHDRAW");
    }

    public PageResult<WithdrawOrderVO> pageH5Orders(WithdrawPageQuery query) {
        query.setUserId(SecurityUtils.getCurrentUserId());
        return pageOrdersInternal(query, false);
    }

    public PageResult<WithdrawOrderVO> pageAdminOrders(WithdrawPageQuery query) {
        return pageOrdersInternal(query, true);
    }

    private PageResult<WithdrawOrderVO> pageOrdersInternal(WithdrawPageQuery query, boolean withMemberAccount) {
        List<Long> accountUserIds = null;
        if (withMemberAccount && StringUtils.hasText(query.getAccount())) {
            accountUserIds = memberQueryApi.findUserIdsByAccountLike(query.getAccount().trim());
            if (accountUserIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
            }
        }
        List<Long> keywordUserIds = null;
        if (withMemberAccount && StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            keywordUserIds = new ArrayList<>(memberQueryApi.findUserIdsByAccountLike(kw));
            if (kw.matches("^\\d+$")) {
                try {
                    long kwId = Long.parseLong(kw);
                    if (kwId > 0 && !keywordUserIds.contains(kwId)) {
                        keywordUserIds.add(kwId);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            if (keywordUserIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
            }
        }

        LambdaQueryWrapper<FinanceWithdrawOrder> wrapper = new LambdaQueryWrapper<FinanceWithdrawOrder>()
                .eq(query.getUserId() != null, FinanceWithdrawOrder::getUserId, query.getUserId())
                .in(accountUserIds != null, FinanceWithdrawOrder::getUserId, accountUserIds)
                .in(keywordUserIds != null, FinanceWithdrawOrder::getUserId, keywordUserIds)
                .eq(StringUtils.hasText(query.getOrderNo()), FinanceWithdrawOrder::getOrderNo, query.getOrderNo())
                .eq(query.getStatus() != null, FinanceWithdrawOrder::getStatus, query.getStatus())
                .orderByDesc(FinanceWithdrawOrder::getId);

        Page<FinanceWithdrawOrder> page = withdrawOrderMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<FinanceWithdrawOrder> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = withMemberAccount
                ? memberQueryApi.batchGetMembers(records.stream().map(FinanceWithdrawOrder::getUserId).toList())
                : Collections.emptyMap();

        List<WithdrawOrderVO> vos = records.stream().map(o -> {
            MemberBriefDTO m = memberMap.get(o.getUserId());
            return toVO(o, m != null ? m.getAccount() : null);
        }).toList();

        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public void lockOrder(Long id) {
        FinanceWithdrawOrder order = withdrawOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != FinanceWithdrawOrder.STATUS_PENDING) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED);
        }
        Long adminId = SecurityUtils.getCurrentUserId();
        String adminName = SecurityUtils.getCurrentAccount();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = withdrawOrderMapper.lockIfAvailable(id, adminId, adminName, now);
        if (updated != 1) {
            FinanceWithdrawOrder latest = withdrawOrderMapper.selectById(id);
            if (latest == null || latest.getStatus() == null || latest.getStatus() != FinanceWithdrawOrder.STATUS_PENDING) {
                throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED);
            }
            throw new BizException(ErrorCode.BIZ_ERROR, "该订单已被其他审核员锁定");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void unlockOrder(Long id) {
        FinanceWithdrawOrder order = withdrawOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != FinanceWithdrawOrder.STATUS_PENDING) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED);
        }
        if (order.getLockAdminId() == null) {
            return;
        }
        Long adminId = SecurityUtils.getCurrentUserId();
        boolean isSuperAdmin = SecurityUtils.hasRole("SUPER_ADMIN");
        if (!order.getLockAdminId().equals(adminId) && !isSuperAdmin) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅锁单人本人或超级管理员可解锁");
        }
        withdrawOrderMapper.unlockById(id);
    }

    public AutoWithdrawConfigVO getAutoWithdrawConfig() {
        boolean enabled = "true".equalsIgnoreCase(sysConfigQueryApi.getString("auto_withdraw_enabled", "false"));
        BigDecimal maxAmount = sysConfigQueryApi.getDecimal("auto_withdraw_max_amount", new BigDecimal("100.00"));
        return new AutoWithdrawConfigVO(enabled, maxAmount);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateAutoWithdrawConfig(AutoWithdrawConfigReq req) {
        sysConfigMutationApi.upsertValue(
                "auto_withdraw_enabled",
                "是否开启小额自动出款",
                Boolean.TRUE.equals(req.getEnabled()) ? "true" : "false",
                "finance",
                "开启后低于阈值且无风控黑名单的提现自动完成出款"
        );
        sysConfigMutationApi.upsertValue(
                "auto_withdraw_max_amount",
                "自动出款单笔金额上限",
                req.getMaxAmount().setScale(2, RoundingMode.HALF_UP).toPlainString(),
                "finance",
                "自动出款最大允许单笔金额"
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, AuditActionReq req) {
        FinanceWithdrawOrder order = withdrawOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现订单不存在");
        }
        Long adminId = SecurityUtils.getCurrentUserId();
        if (order.getLockAdminId() != null && !order.getLockAdminId().equals(adminId)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该订单已被其他审核员锁定");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String adminAccount = SecurityUtils.getCurrentAccount();
        String remark = (req != null && StringUtils.hasText(req.getRemark())) ? req.getRemark().trim() : "提现审核通过";

        FinancePayChannel payoutChannel = resolvePayoutChannel(req);
        if (payoutChannel != null && paymentGatewayRouter.isOnlineGateway(payoutChannel)) {
            int updated = withdrawOrderMapper.markPayingIfPendingOrFailedAndUnlockedOrMine(
                    id, payoutChannel.getId(), payoutChannel.getChannelCode(), adminAccount, now, remark, adminId);
            if (updated != 1) {
                throwLockOrHandledException(id, adminId);
            }
            submitPayoutInternal(order, payoutChannel, now);
            return;
        }

        int updated = withdrawOrderMapper.updateStatusIfPendingAndUnlockedOrMine(
                id, FinanceWithdrawOrder.STATUS_APPROVED, adminAccount, now, remark, adminId);
        if (updated != 1) {
            throwLockOrHandledException(id, adminId);
        }

        int walletUpdated = walletMapper.confirmFrozenWithdraw(order.getUserId(), order.getAmount(), now);
        if (walletUpdated != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "冻结余额核销失败");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, AuditActionReq req) {
        FinanceWithdrawOrder order = withdrawOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现订单不存在");
        }
        Long adminId = SecurityUtils.getCurrentUserId();
        if (order.getLockAdminId() != null && !order.getLockAdminId().equals(adminId)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该订单已被其他审核员锁定");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String adminAccount = SecurityUtils.getCurrentAccount();
        String remark = (req != null && StringUtils.hasText(req.getRemark())) ? req.getRemark().trim() : "提现审核驳回";

        int updated = withdrawOrderMapper.rejectIfPendingOrFailedAndUnlockedOrMine(
                id, adminAccount, now, remark, adminId);
        if (updated != 1) {
            throwLockOrHandledException(id, adminId);
        }

        int walletUpdated = walletMapper.unfreezeForWithdrawReject(order.getUserId(), order.getAmount(), now);
        if (walletUpdated != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "冻结余额退回失败");
        }

        ledgerHelper.appendLedgerAfterBalanceUpdate(
                order.getUserId(), BIZ_WITHDRAW_REJECT_REFUND, order.getOrderNo(), order.getAmount(), remark, now);
    }

    /**
     * 批量操作提现订单：安全红线 — 严禁 APPROVE / PAYOUT，仅允许 WATCH / UNWATCH / REJECT。
     */
    public BatchActionResultVO batchAction(WithdrawBatchActionReq req) {
        if (req.getIds() == null || req.getIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要操作的提现订单");
        }
        if (req.getIds().size() > 100) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单次批量操作最多支持 100 条");
        }
        String action = req.getAction().trim().toUpperCase(Locale.ROOT);
        if (!"WATCH".equals(action) && !"UNWATCH".equals(action) && !"REJECT".equals(action)) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "出于资金安全红线，提现批量操作仅支持 WATCH / UNWATCH / REJECT，严禁批量通过或批量打款");
        }
        if ("REJECT".equals(action) && !StringUtils.hasText(req.getRemark())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "批量驳回提现订单必须填写驳回备注");
        }

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        String remark = StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : "";

        List<BatchActionResultVO.ItemResult> results = new ArrayList<>();
        for (Long id : req.getIds()) {
            try {
                txTemplate.executeWithoutResult(status -> {
                    switch (action) {
                        case "WATCH" -> updateRiskStatus(id, "WATCH", StringUtils.hasText(remark) ? remark : "人工标红重点关注");
                        case "UNWATCH" -> updateRiskStatus(id, "NORMAL", "");
                        case "REJECT" -> {
                            AuditActionReq single = new AuditActionReq();
                            single.setRemark(remark);
                            reject(id, single);
                        }
                        default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的提现批量动作: " + action);
                    }
                });
                results.add(BatchActionResultVO.ItemResult.ok(id, "处理成功"));
            } catch (Exception ex) {
                results.add(BatchActionResultVO.ItemResult.fail(id, ex.getMessage()));
            }
        }
        return BatchActionResultVO.of(results);
    }

    private void updateRiskStatus(Long id, String riskStatus, String riskRemark) {
        FinanceWithdrawOrder order = withdrawOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现订单不存在");
        }
        order.setRiskStatus(riskStatus);
        order.setRiskRemark(riskRemark == null ? "" : riskRemark);
        withdrawOrderMapper.updateById(order);
    }

    public void exportWithdrawCsv(WithdrawPageQuery query, HttpServletResponse response) throws IOException {
        List<Long> accountUserIds = StringUtils.hasText(query.getAccount())
                ? memberQueryApi.findUserIdsByAccountLike(query.getAccount().trim()) : null;
        List<Long> keywordUserIds = null;
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            keywordUserIds = new ArrayList<>(memberQueryApi.findUserIdsByAccountLike(kw));
            if (kw.matches("^\\d+$")) {
                try {
                    long kwId = Long.parseLong(kw);
                    if (kwId > 0 && !keywordUserIds.contains(kwId)) {
                        keywordUserIds.add(kwId);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        List<Long> finalKeywordIds = keywordUserIds;
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));
        Map<Long, String> accountCache = new HashMap<>();
        List<String> headers = List.of("订单号", "会员ID", "会员账号", "提现金额", "手续费", "实付金额", "代付通道", "代付状态", "风险标记", "风险说明", "订单状态", "审核人", "备注", "申请时间", "审核时间");

        CsvExportHelper.writeBatchedCsv(
                response,
                "withdraw_orders.csv",
                headers,
                pageNo -> {
                    if ((accountUserIds != null && accountUserIds.isEmpty())
                            || (finalKeywordIds != null && finalKeywordIds.isEmpty())) {
                        return Collections.emptyList();
                    }
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    List<FinanceWithdrawOrder> batch = withdrawOrderMapper.selectList(
                            new LambdaQueryWrapper<FinanceWithdrawOrder>()
                                    .eq(query.getUserId() != null, FinanceWithdrawOrder::getUserId, query.getUserId())
                                    .in(accountUserIds != null, FinanceWithdrawOrder::getUserId, accountUserIds)
                                    .in(finalKeywordIds != null, FinanceWithdrawOrder::getUserId, finalKeywordIds)
                                    .eq(StringUtils.hasText(query.getOrderNo()), FinanceWithdrawOrder::getOrderNo, query.getOrderNo())
                                    .eq(query.getStatus() != null, FinanceWithdrawOrder::getStatus, query.getStatus())
                                    .orderByDesc(FinanceWithdrawOrder::getId)
                                    .last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset)
                    );
                    if (!batch.isEmpty()) {
                        Set<Long> missing = batch.stream().map(FinanceWithdrawOrder::getUserId)
                                .filter(uid -> uid != null && !accountCache.containsKey(uid))
                                .collect(Collectors.toSet());
                        if (!missing.isEmpty()) {
                            memberQueryApi.batchGetMembers(missing)
                                    .forEach((uid, m) -> accountCache.put(uid, m.getAccount()));
                        }
                    }
                    return batch;
                },
                o -> List.of(
                        o.getOrderNo(),
                        o.getUserId(),
                        accountCache.getOrDefault(o.getUserId(), ""),
                        o.getAmount() == null ? "0" : o.getAmount().toPlainString(),
                        o.getFeeAmount() == null ? "0" : o.getFeeAmount().toPlainString(),
                        o.getActualAmount() == null ? "0" : o.getActualAmount().toPlainString(),
                        o.getChannelCode(),
                        o.getPayoutStatus(),
                        o.getRiskStatus() == null ? "NORMAL" : o.getRiskStatus(),
                        o.getRiskRemark(),
                        switch (o.getStatus() == null ? -1 : o.getStatus()) {
                            case 0 -> "待审核";
                            case 1 -> "已通过";
                            case 2 -> "已驳回";
                            case 3 -> "代付中";
                            case 4 -> "已代付";
                            case 5 -> "代付失败";
                            default -> String.valueOf(o.getStatus());
                        },
                        o.getAuditBy(),
                        o.getRemark(),
                        CsvExportHelper.formatTime(o.getCreateTime(), siteZone),
                        CsvExportHelper.formatTime(o.getAuditTime(), siteZone)
                )
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public FinanceRechargeService.NotifyHandleOutcome handleGatewayPayoutNotify(FinancePayChannel channel,
                                                                              GatewayPayoutNotifyResult notify) {
        FinanceWithdrawOrder order = withdrawOrderMapper.selectOne(
                new LambdaQueryWrapper<FinanceWithdrawOrder>()
                        .eq(FinanceWithdrawOrder::getOrderNo, notify.getOrderNo())
                        .last("LIMIT 1")
        );
        if (order == null) {
            return new FinanceRechargeService.NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_PASS,
                    FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "提现订单不存在: " + notify.getOrderNo(),
                    "order_not_found"
            );
        }
        if (order.getStatus() != null && order.getStatus() == FinanceWithdrawOrder.STATUS_PAID) {
            return new FinanceRechargeService.NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_DUPLICATE,
                    FinanceGatewayNotifyLog.PROCESS_SUCCESS,
                    "重复代付回调，订单已出款",
                    "success"
            );
        }
        if (order.getStatus() == null || order.getStatus() != FinanceWithdrawOrder.STATUS_PAYING) {
            return new FinanceRechargeService.NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_PASS,
                    FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "提现订单当前状态不可处理回调: status=" + order.getStatus(),
                    "invalid_status"
            );
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime paidTime = notify.getPaidTime() != null ? notify.getPaidTime() : now;

        if (notify.isPayoutSuccess()) {
            int updated = withdrawOrderMapper.markPaidIfPaying(order.getId(), notify.getThirdPartyOrderNo(), paidTime);
            if (updated == 1) {
                int walletUpdated = walletMapper.confirmFrozenWithdraw(order.getUserId(), order.getAmount(), now);
                if (walletUpdated != 1) {
                    throw new BizException(ErrorCode.BIZ_ERROR, "代付成功核销冻结余额失败");
                }
            }
        } else {
            String errMsg = StringUtils.hasText(notify.getErrorMsg()) ? notify.getErrorMsg() : "三方代付回调返回失败";
            withdrawOrderMapper.markPayFailedIfPaying(order.getId(), notify.getThirdPartyOrderNo(), errMsg);
        }

        return new FinanceRechargeService.NotifyHandleOutcome(
                FinanceGatewayNotifyLog.VERIFY_PASS,
                FinanceGatewayNotifyLog.PROCESS_SUCCESS,
                "",
                StringUtils.hasText(notify.getResponseBody()) ? notify.getResponseBody() : "success"
        );
    }

    private FinancePayChannel resolvePayoutChannel(AuditActionReq req) {
        if (req != null && StringUtils.hasText(req.getChannelCode())) {
            FinancePayChannel channel = payChannelService.findByCode(req.getChannelCode());
            if (channel == null || channel.getStatus() == null || channel.getStatus() != 1) {
                throw new BizException(ErrorCode.BIZ_ERROR, "指定的代付通道不存在或已停用");
            }
            if ("RECHARGE".equalsIgnoreCase(channel.getBizScene())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "该通道仅支持充值，不支持代付");
            }
            return channel;
        }
        return payChannelService.findDefaultWithdrawGatewayChannel();
    }

    private void submitPayoutInternal(FinanceWithdrawOrder order, FinancePayChannel payoutChannel, LocalDateTime now) {
        PaymentGatewayAdapter adapter = paymentGatewayRouter.getRequiredAdapter(payoutChannel.getGatewayCode());
        GatewayPayoutResult result = adapter.submitPayout(payoutChannel, GatewayPayoutRequest.builder()
                .orderNo(order.getOrderNo())
                .amount(order.getActualAmount())
                .currency(StringUtils.hasText(payoutChannel.getCurrency()) ? payoutChannel.getCurrency() : "CNY")
                .userId(order.getUserId())
                .bankSnapshotJson(order.getBankSnapshotJson())
                .notifyUrl(payoutChannel.getNotifyUrl())
                .remark(order.getRemark())
                .build());

        if (GatewayPayoutResult.STATUS_SUCCESS.equalsIgnoreCase(result.getSyncFinalStatus())) {
            int updated = withdrawOrderMapper.markPaidIfPaying(order.getId(), result.getThirdPartyOrderNo(), now);
            if (updated == 1) {
                int walletUpdated = walletMapper.confirmFrozenWithdraw(order.getUserId(), order.getAmount(), now);
                if (walletUpdated != 1) {
                    throw new BizException(ErrorCode.BIZ_ERROR, "代付成功核销冻结余额失败");
                }
            }
        } else if (!result.isAccepted() || GatewayPayoutResult.STATUS_FAILED.equalsIgnoreCase(result.getSyncFinalStatus())) {
            String errMsg = StringUtils.hasText(result.getErrorMsg()) ? result.getErrorMsg() : "代付提交失败";
            withdrawOrderMapper.markPayFailedIfPaying(order.getId(), result.getThirdPartyOrderNo(), errMsg);
        } else if (StringUtils.hasText(result.getThirdPartyOrderNo())) {
            FinanceWithdrawOrder patch = new FinanceWithdrawOrder();
            patch.setId(order.getId());
            patch.setThirdPartyOrderNo(result.getThirdPartyOrderNo());
            withdrawOrderMapper.updateById(patch);
        }
    }

    private void throwLockOrHandledException(Long id, Long adminId) {
        FinanceWithdrawOrder latest = withdrawOrderMapper.selectById(id);
        if (latest != null && latest.getStatus() != null
                && (latest.getStatus() == FinanceWithdrawOrder.STATUS_PENDING
                || latest.getStatus() == FinanceWithdrawOrder.STATUS_PAY_FAILED)
                && latest.getLockAdminId() != null && !latest.getLockAdminId().equals(adminId)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该订单已被其他审核员锁定");
        }
        throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED);
    }

    private String toJson(BankCardSnapshotDTO dto) {
        try {
            return objectMapper.writeValueAsString(dto);
        } catch (JsonProcessingException e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "银行卡快照序列化失败");
        }
    }

    private void assertWithdrawAccountTypeEnabled(String accountType) {
        if (!StringUtils.hasText(accountType)) {
            return;
        }
        String raw = sysConfigQueryApi.getString("site_feature_flags_json", null);
        if (!StringUtils.hasText(raw)) {
            return;
        }
        try {
            Map<String, Object> flags = objectMapper.readValue(raw, new com.fasterxml.jackson.core.type.TypeReference<>() {});
            Object wtObj = flags.get("enabledWithdrawTypes");
            if (!(wtObj instanceof List<?> list) || list.isEmpty()) {
                return;
            }
            List<String> enabled = list.stream()
                    .filter(String.class::isInstance)
                    .map(s -> ((String) s).trim().toUpperCase())
                    .toList();
            String norm = accountType.trim().toUpperCase(java.util.Locale.ROOT);
            boolean allowed = switch (norm) {
                case "BANK", "BANK_CARD" -> enabled.contains("BANK_CARD");
                case "USDT", "USDT_TRC20" -> enabled.contains("USDT_TRC20");
                case "PIX" -> enabled.contains("PIX");
                case "UPI" -> enabled.contains("UPI");
                case "GCASH" -> enabled.contains("GCASH");
                case "PAYMAYA" -> enabled.contains("PAYMAYA");
                case "EWALLET" -> enabled.contains("UPI") || enabled.contains("PIX")
                        || enabled.contains("GCASH") || enabled.contains("PAYMAYA");
                default -> true;
            };
            if (!allowed) {
                throw new BizException(ErrorCode.FORBIDDEN, "当前站点未开启该提现账户类型：" + norm);
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "站点提现策略配置异常，请联系管理员");
        }
    }

    private WithdrawOrderVO toVO(FinanceWithdrawOrder o, String memberAccount) {
        WithdrawOrderVO vo = new WithdrawOrderVO();
        vo.setId(o.getId());
        vo.setOrderNo(o.getOrderNo());
        vo.setUserId(o.getUserId());
        vo.setMemberAccount(memberAccount);
        vo.setBankCardId(o.getBankCardId());
        vo.setBankSnapshotJson(o.getBankSnapshotJson());
        vo.setBankSnapshot(parseBankSnapshot(o.getBankSnapshotJson()));
        vo.setAmount(o.getAmount());
        vo.setFeeAmount(o.getFeeAmount());
        vo.setActualAmount(o.getActualAmount());
        vo.setChannelId(o.getChannelId());
        vo.setChannelCode(o.getChannelCode());
        vo.setThirdPartyOrderNo(o.getThirdPartyOrderNo());
        vo.setPayoutStatus(o.getPayoutStatus());
        vo.setPayoutErrorMsg(o.getPayoutErrorMsg());
        vo.setPaidTime(o.getPaidTime());
        vo.setStatus(o.getStatus());
        vo.setAuditBy(o.getAuditBy());
        vo.setAuditTime(o.getAuditTime());
        vo.setLockAdminId(o.getLockAdminId());
        vo.setLockAdminName(o.getLockAdminName());
        vo.setLockedAt(o.getLockedAt());
        vo.setRiskStatus(o.getRiskStatus() == null ? "NORMAL" : o.getRiskStatus());
        vo.setRiskRemark(o.getRiskRemark() == null ? "" : o.getRiskRemark());
        vo.setRemark(o.getRemark());
        vo.setCreateTime(o.getCreateTime());
        return vo;
    }

    private BankCardSnapshotDTO parseBankSnapshot(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, BankCardSnapshotDTO.class);
        } catch (Exception ex) {
            log.warn("提现订单银行卡快照反序列化失败: err={}", ex.getMessage());
            return null;
        }
    }
}
