package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.event.RechargeApprovedEvent;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.finance.dto.AuditActionReq;
import com.gamenext.finance.dto.RechargeCreateReq;
import com.gamenext.finance.dto.RechargeOrderVO;
import com.gamenext.finance.dto.RechargePageQuery;
import com.gamenext.finance.entity.FinanceGatewayNotifyLog;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.entity.FinanceRechargeOrder;
import com.gamenext.finance.gateway.PaymentGatewayAdapter;
import com.gamenext.finance.gateway.PaymentGatewayRouter;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayRequest;
import com.gamenext.finance.gateway.model.GatewayPayResult;
import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FinanceRechargeService {

    public static final String BIZ_RECHARGE = "RECHARGE";
    public static final String BIZ_RECHARGE_BONUS = "RECHARGE_BONUS";

    private final FinanceRechargeOrderMapper rechargeOrderMapper;
    private final FinanceWalletMapper walletMapper;
    private final FinanceLedgerHelper ledgerHelper;
    private final FinancePayChannelService payChannelService;
    private final PaymentGatewayRouter paymentGatewayRouter;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(rollbackFor = Exception.class)
    public RechargeOrderVO createOrder(RechargeCreateReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.getRequiredActiveMember(userId);

        String channelKey = StringUtils.hasText(req.getChannelCode())
                ? req.getChannelCode().trim()
                : (req.getChannelName() == null ? "" : req.getChannelName().trim());
        if (!StringUtils.hasText(channelKey)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "充值渠道不能为空");
        }

        BigDecimal amount = req.getAmount().setScale(4, RoundingMode.HALF_UP);
        FinancePayChannel matchedChannel = payChannelService.findByNameOrCode(channelKey);
        if (matchedChannel != null) {
            if (matchedChannel.getStatus() == null || matchedChannel.getStatus() != 1) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该支付通道已停用，请选择其他通道");
            }
            if ("WITHDRAW".equalsIgnoreCase(matchedChannel.getBizScene())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "该通道仅支持代付，不支持充值");
            }
            if (amount.compareTo(matchedChannel.getMinAmount()) < 0
                    || amount.compareTo(matchedChannel.getMaxAmount()) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "充值金额需在 " + matchedChannel.getMinAmount().stripTrailingZeros().toPlainString()
                                + " ~ " + matchedChannel.getMaxAmount().stripTrailingZeros().toPlainString() + " 之间");
            }
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        BigDecimal bonusRate = (matchedChannel != null && matchedChannel.getBonusRate() != null)
                ? matchedChannel.getBonusRate()
                : BigDecimal.ZERO;
        BigDecimal feeRate = (matchedChannel != null && matchedChannel.getFeeRate() != null)
                ? matchedChannel.getFeeRate()
                : BigDecimal.ZERO;
        BigDecimal fixedFee = (matchedChannel != null && matchedChannel.getFixedFee() != null)
                ? matchedChannel.getFixedFee()
                : BigDecimal.ZERO;

        BigDecimal bonusAmount = amount.multiply(bonusRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal feeAmount = amount.multiply(feeRate).add(fixedFee).setScale(4, RoundingMode.HALF_UP);

        FinanceRechargeOrder order = new FinanceRechargeOrder();
        order.setOrderNo(FinanceNoGenerator.nextNo("RCG"));
        order.setUserId(userId);
        order.setAmount(amount);
        order.setChannelName(matchedChannel != null ? matchedChannel.getChannelName() : channelKey);
        order.setChannelId(matchedChannel != null ? matchedChannel.getId() : null);
        order.setChannelCode(matchedChannel != null ? matchedChannel.getChannelCode() : "");
        order.setBonusAmount(bonusAmount);
        order.setFeeAmount(feeAmount);
        order.setPayActionType("OFFLINE");
        order.setPayUrl("");
        order.setNotifyStatus("NONE");
        order.setClientIp(resolveClientIp());
        order.setStatus(FinanceRechargeOrder.STATUS_PENDING);
        order.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        order.setCreateTime(now);

        if (paymentGatewayRouter.isOnlineGateway(matchedChannel)) {
            PaymentGatewayAdapter adapter = paymentGatewayRouter.getRequiredAdapter(matchedChannel.getGatewayCode());
            GatewayPayResult payResult = adapter.createPayOrder(matchedChannel, GatewayPayRequest.builder()
                    .orderNo(order.getOrderNo())
                    .amount(amount)
                    .currency(StringUtils.hasText(matchedChannel.getCurrency()) ? matchedChannel.getCurrency() : "CNY")
                    .userId(userId)
                    .clientIp(order.getClientIp())
                    .notifyUrl(matchedChannel.getNotifyUrl())
                    .returnUrl(matchedChannel.getReturnUrl())
                    .remark(order.getRemark())
                    .build());
            if (!payResult.isSuccess()) {
                throw new BizException(ErrorCode.BIZ_ERROR,
                        StringUtils.hasText(payResult.getErrorMsg()) ? payResult.getErrorMsg() : "拉起支付网关失败");
            }
            order.setThirdPartyOrderNo(payResult.getThirdPartyOrderNo());
            order.setPayActionType(StringUtils.hasText(payResult.getPayActionType()) ? payResult.getPayActionType() : "REDIRECT");
            order.setPayUrl(payResult.getPayUrl() == null ? "" : payResult.getPayUrl());
            order.setPayPayloadJson(payResult.getPayPayloadJson());
            order.setExpireTime(payResult.getExpireTime());
        }

        rechargeOrderMapper.insert(order);
        return toVO(order, null);
    }

    public PageResult<RechargeOrderVO> pageH5Orders(RechargePageQuery query) {
        query.setUserId(SecurityUtils.getCurrentUserId());
        return pageOrdersInternal(query, false);
    }

    public PageResult<RechargeOrderVO> pageAdminOrders(RechargePageQuery query) {
        return pageOrdersInternal(query, true);
    }

    private PageResult<RechargeOrderVO> pageOrdersInternal(RechargePageQuery query, boolean withMemberAccount) {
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

        LambdaQueryWrapper<FinanceRechargeOrder> wrapper = new LambdaQueryWrapper<FinanceRechargeOrder>()
                .eq(query.getUserId() != null, FinanceRechargeOrder::getUserId, query.getUserId())
                .in(accountUserIds != null, FinanceRechargeOrder::getUserId, accountUserIds)
                .in(keywordUserIds != null, FinanceRechargeOrder::getUserId, keywordUserIds)
                .eq(StringUtils.hasText(query.getOrderNo()), FinanceRechargeOrder::getOrderNo, query.getOrderNo())
                .eq(query.getStatus() != null, FinanceRechargeOrder::getStatus, query.getStatus())
                .orderByDesc(FinanceRechargeOrder::getId);

        Page<FinanceRechargeOrder> page = rechargeOrderMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<FinanceRechargeOrder> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = withMemberAccount
                ? memberQueryApi.batchGetMembers(records.stream().map(FinanceRechargeOrder::getUserId).toList())
                : Collections.emptyMap();

        List<RechargeOrderVO> vos = records.stream().map(o -> {
            MemberBriefDTO m = memberMap.get(o.getUserId());
            return toVO(o, m != null ? m.getAccount() : null);
        }).toList();

        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, AuditActionReq req) {
        FinanceRechargeOrder order = rechargeOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "充值订单不存在");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String adminAccount = SecurityUtils.getCurrentAccount();
        String remark = (req != null && StringUtils.hasText(req.getRemark())) ? req.getRemark().trim() : "审核通过入账";

        int updated = rechargeOrderMapper.updateStatusIfPending(
                id, FinanceRechargeOrder.STATUS_APPROVED, adminAccount, now, remark);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED);
        }

        creditWalletAndPublish(order, remark, now);
    }

    @Transactional(rollbackFor = Exception.class)
    public NotifyHandleOutcome handleGatewayPayNotify(FinancePayChannel channel, GatewayPayNotifyResult notify) {
        FinanceRechargeOrder order = rechargeOrderMapper.selectOne(
                new LambdaQueryWrapper<FinanceRechargeOrder>()
                        .eq(FinanceRechargeOrder::getOrderNo, notify.getOrderNo())
                        .last("LIMIT 1")
        );
        if (order == null) {
            return new NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_PASS,
                    FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "订单不存在: " + notify.getOrderNo(),
                    "order_not_found"
            );
        }

        if (order.getAmount().compareTo(notify.getPaidAmount()) != 0) {
            return new NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_AMOUNT_MISMATCH,
                    FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "回调金额与订单金额不符: order=" + order.getAmount() + ", paid=" + notify.getPaidAmount(),
                    "amount_mismatch"
            );
        }

        if (!notify.isPaidSuccess()) {
            return new NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_PASS,
                    FinanceGatewayNotifyLog.PROCESS_SUCCESS,
                    "非成功状态通知已忽略",
                    "success"
            );
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime paidTime = notify.getPaidTime() != null ? notify.getPaidTime() : now;
        String remark = "三方网关回调入账(" + channel.getChannelCode() + ")";

        int updated = rechargeOrderMapper.markPaidByGatewayIfPending(
                order.getId(),
                notify.getThirdPartyOrderNo(),
                notify.getPaidAmount(),
                paidTime,
                "GATEWAY_NOTIFY",
                now,
                remark
        );
        if (updated != 1) {
            FinanceRechargeOrder latest = rechargeOrderMapper.selectById(order.getId());
            if (latest != null && latest.getStatus() != null && latest.getStatus() == FinanceRechargeOrder.STATUS_APPROVED) {
                return new NotifyHandleOutcome(
                        FinanceGatewayNotifyLog.VERIFY_DUPLICATE,
                        FinanceGatewayNotifyLog.PROCESS_SUCCESS,
                        "重复回调，订单已入账",
                        "success"
                );
            }
            return new NotifyHandleOutcome(
                    FinanceGatewayNotifyLog.VERIFY_PASS,
                    FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "订单状态不可入账: status=" + (latest != null ? latest.getStatus() : null),
                    "invalid_status"
            );
        }

        creditWalletAndPublish(order, remark, now);
        return new NotifyHandleOutcome(
                FinanceGatewayNotifyLog.VERIFY_PASS,
                FinanceGatewayNotifyLog.PROCESS_SUCCESS,
                "",
                StringUtils.hasText(notify.getResponseBody()) ? notify.getResponseBody() : "success"
        );
    }

    private void creditWalletAndPublish(FinanceRechargeOrder order, String remark, LocalDateTime now) {
        BigDecimal multiplier = sysConfigQueryApi.getDecimal("recharge_turnover_multiplier", BigDecimal.ONE);
        if (multiplier == null || multiplier.compareTo(BigDecimal.ZERO) < 0) {
            multiplier = BigDecimal.ONE;
        }
        BigDecimal addedTurnover = order.getAmount().multiply(multiplier).setScale(4, RoundingMode.HALF_UP);

        int walletUpdated = walletMapper.addBonusAndTurnover(order.getUserId(), order.getAmount(), addedTurnover, now);
        if (walletUpdated != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }

        ledgerHelper.appendLedgerAfterBalanceUpdate(
                order.getUserId(), BIZ_RECHARGE, order.getOrderNo(), order.getAmount(), remark, now);

        if (order.getBonusAmount() != null && order.getBonusAmount().compareTo(BigDecimal.ZERO) > 0) {
            walletMapper.addBalance(order.getUserId(), order.getBonusAmount(), now);
            ledgerHelper.appendLedgerAfterBalanceUpdate(
                    order.getUserId(), BIZ_RECHARGE_BONUS, order.getOrderNo(), order.getBonusAmount(), "通道充值赠送", now);
        }

        eventPublisher.publishEvent(new RechargeApprovedEvent(order.getOrderNo(), order.getUserId(), order.getAmount()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, AuditActionReq req) {
        FinanceRechargeOrder order = rechargeOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "充值订单不存在");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String adminAccount = SecurityUtils.getCurrentAccount();
        String remark = (req != null && StringUtils.hasText(req.getRemark())) ? req.getRemark().trim() : "审核驳回";

        int updated = rechargeOrderMapper.updateStatusIfPending(
                id, FinanceRechargeOrder.STATUS_REJECTED, adminAccount, now, remark);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED);
        }
    }

    private String resolveClientIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return "";
        }
        HttpServletRequest request = attrs.getRequest();
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "" : request.getRemoteAddr();
    }

    private RechargeOrderVO toVO(FinanceRechargeOrder o, String memberAccount) {
        RechargeOrderVO vo = new RechargeOrderVO();
        vo.setId(o.getId());
        vo.setOrderNo(o.getOrderNo());
        vo.setUserId(o.getUserId());
        vo.setMemberAccount(memberAccount);
        vo.setAmount(o.getAmount());
        vo.setChannelName(o.getChannelName());
        vo.setChannelId(o.getChannelId());
        vo.setChannelCode(o.getChannelCode());
        vo.setPayAmount(o.getPayAmount());
        vo.setBonusAmount(o.getBonusAmount());
        vo.setFeeAmount(o.getFeeAmount());
        vo.setThirdPartyOrderNo(o.getThirdPartyOrderNo());
        vo.setPayActionType(o.getPayActionType());
        vo.setPayUrl(o.getPayUrl());
        vo.setPayPayloadJson(o.getPayPayloadJson());
        vo.setExpireTime(o.getExpireTime());
        vo.setPaidTime(o.getPaidTime());
        vo.setNotifyStatus(o.getNotifyStatus());
        vo.setStatus(o.getStatus());
        vo.setAuditBy(o.getAuditBy());
        vo.setAuditTime(o.getAuditTime());
        vo.setRemark(o.getRemark());
        vo.setCreateTime(o.getCreateTime());
        return vo;
    }

    public record NotifyHandleOutcome(int verifyStatus, int processStatus, String errorMsg, String responseBody) {
    }
}
