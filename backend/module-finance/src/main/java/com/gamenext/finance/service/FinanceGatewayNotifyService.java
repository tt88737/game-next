package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.result.PageResult;
import com.gamenext.finance.dto.FinanceGatewayNotifyLogVO;
import com.gamenext.finance.dto.NotifyLogPageQuery;
import com.gamenext.finance.entity.FinanceGatewayNotifyLog;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.GatewayCryptoUtils;
import com.gamenext.finance.gateway.PaymentGatewayAdapter;
import com.gamenext.finance.gateway.PaymentGatewayRouter;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.mapper.FinanceGatewayNotifyLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FinanceGatewayNotifyService {

    private final FinancePayChannelService payChannelService;
    private final PaymentGatewayRouter paymentGatewayRouter;
    private final FinanceRechargeService rechargeService;
    private final FinanceWithdrawService withdrawService;
    private final FinanceGatewayNotifyLogMapper notifyLogMapper;
    private final ObjectMapper objectMapper;

    public String handleNotify(String channelCode,
                               String clientIp,
                               Map<String, String> headers,
                               String rawBody) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Map<String, Object> parsedBody = GatewayCryptoUtils.parseJsonMap(rawBody);
        String bizType = resolveBizType(parsedBody);

        FinanceGatewayNotifyLog log = new FinanceGatewayNotifyLog();
        log.setNotifyId(asString(parsedBody.get("notifyId")));
        log.setBizType(bizType);
        log.setChannelCode(channelCode == null ? "" : channelCode.trim().toUpperCase());
        log.setOrderNo(asString(parsedBody.get("orderNo")));
        log.setThirdPartyOrderNo(asString(parsedBody.get("thirdPartyOrderNo")));
        log.setClientIp(clientIp == null ? "" : clientIp);
        log.setRequestHeaders(maskHeadersJson(headers));
        log.setRequestBody(rawBody == null ? "" : rawBody);
        log.setVerifyStatus(FinanceGatewayNotifyLog.VERIFY_PENDING);
        log.setProcessStatus(FinanceGatewayNotifyLog.PROCESS_PENDING);
        log.setErrorMsg("");
        log.setResponseBody("");
        log.setCreateTime(now);
        log.setUpdateTime(now);
        notifyLogMapper.insert(log);

        FinancePayChannel channel = payChannelService.findByCode(channelCode);
        if (channel == null || channel.getStatus() == null || channel.getStatus() != 1) {
            return finishLog(log, FinanceGatewayNotifyLog.VERIFY_FAIL, FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "支付通道不存在或已停用", "channel_not_found");
        }
        if (!paymentGatewayRouter.isOnlineGateway(channel)) {
            return finishLog(log, FinanceGatewayNotifyLog.VERIFY_FAIL, FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "线下通道不支持异步回调", "offline_channel");
        }
        if (!GatewayCryptoUtils.isIpAllowed(channel.getIpWhitelist(), clientIp)) {
            return finishLog(log, FinanceGatewayNotifyLog.VERIFY_FAIL, FinanceGatewayNotifyLog.PROCESS_FAIL,
                    "回调来源IP不在白名单: " + clientIp, "ip_forbidden");
        }

        PaymentGatewayAdapter adapter = paymentGatewayRouter.getRequiredAdapter(channel.getGatewayCode());
        try {
            if ("WITHDRAW".equalsIgnoreCase(bizType)) {
                GatewayPayoutNotifyResult parsed = adapter.verifyAndParsePayoutNotify(channel, headers, rawBody);
                updateParsedKeys(log, parsed.getNotifyId(), parsed.getOrderNo(), parsed.getThirdPartyOrderNo());
                if (!parsed.isVerified()) {
                    return finishLog(log, parsed.getVerifyStatus(), FinanceGatewayNotifyLog.PROCESS_FAIL,
                            parsed.getErrorMsg(), parsed.getResponseBody());
                }
                FinanceRechargeService.NotifyHandleOutcome outcome = withdrawService.handleGatewayPayoutNotify(channel, parsed);
                return finishLog(log, outcome.verifyStatus(), outcome.processStatus(), outcome.errorMsg(), outcome.responseBody());
            } else {
                GatewayPayNotifyResult parsed = adapter.verifyAndParsePayNotify(channel, headers, rawBody);
                updateParsedKeys(log, parsed.getNotifyId(), parsed.getOrderNo(), parsed.getThirdPartyOrderNo());
                if (!parsed.isVerified()) {
                    return finishLog(log, parsed.getVerifyStatus(), FinanceGatewayNotifyLog.PROCESS_FAIL,
                            parsed.getErrorMsg(), parsed.getResponseBody());
                }
                FinanceRechargeService.NotifyHandleOutcome outcome = rechargeService.handleGatewayPayNotify(channel, parsed);
                return finishLog(log, outcome.verifyStatus(), outcome.processStatus(), outcome.errorMsg(), outcome.responseBody());
            }
        } catch (Exception ex) {
            return finishLog(log, FinanceGatewayNotifyLog.VERIFY_PASS, FinanceGatewayNotifyLog.PROCESS_FAIL,
                    ex.getMessage() == null ? "回调处理异常" : ex.getMessage(), "error");
        }
    }

    public PageResult<FinanceGatewayNotifyLogVO> pageNotifyLogs(NotifyLogPageQuery query) {
        LambdaQueryWrapper<FinanceGatewayNotifyLog> wrapper = new LambdaQueryWrapper<FinanceGatewayNotifyLog>()
                .eq(StringUtils.hasText(query.getBizType()), FinanceGatewayNotifyLog::getBizType, query.getBizType())
                .eq(StringUtils.hasText(query.getChannelCode()), FinanceGatewayNotifyLog::getChannelCode, query.getChannelCode())
                .eq(StringUtils.hasText(query.getOrderNo()), FinanceGatewayNotifyLog::getOrderNo, query.getOrderNo())
                .eq(StringUtils.hasText(query.getThirdPartyOrderNo()), FinanceGatewayNotifyLog::getThirdPartyOrderNo, query.getThirdPartyOrderNo())
                .eq(query.getVerifyStatus() != null, FinanceGatewayNotifyLog::getVerifyStatus, query.getVerifyStatus())
                .eq(query.getProcessStatus() != null, FinanceGatewayNotifyLog::getProcessStatus, query.getProcessStatus())
                .orderByDesc(FinanceGatewayNotifyLog::getId);

        Page<FinanceGatewayNotifyLog> page = notifyLogMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<FinanceGatewayNotifyLogVO> vos = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private void updateParsedKeys(FinanceGatewayNotifyLog log, String notifyId, String orderNo, String thirdPartyOrderNo) {
        if (StringUtils.hasText(notifyId)) {
            log.setNotifyId(notifyId);
        }
        if (StringUtils.hasText(orderNo)) {
            log.setOrderNo(orderNo);
        }
        if (StringUtils.hasText(thirdPartyOrderNo)) {
            log.setThirdPartyOrderNo(thirdPartyOrderNo);
        }
    }

    private String finishLog(FinanceGatewayNotifyLog log,
                             int verifyStatus,
                             int processStatus,
                             String errorMsg,
                             String responseBody) {
        log.setVerifyStatus(verifyStatus);
        log.setProcessStatus(processStatus);
        log.setErrorMsg(errorMsg == null ? "" : (errorMsg.length() > 480 ? errorMsg.substring(0, 480) : errorMsg));
        log.setResponseBody(responseBody == null ? "" : responseBody);
        log.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        notifyLogMapper.updateById(log);
        return log.getResponseBody();
    }

    private String resolveBizType(Map<String, Object> body) {
        String explicit = asString(body.get("bizType"));
        if ("WITHDRAW".equalsIgnoreCase(explicit) || "PAYOUT".equalsIgnoreCase(explicit)) {
            return "WITHDRAW";
        }
        String orderNo = asString(body.get("orderNo"));
        if (orderNo.startsWith("WDR")) {
            return "WITHDRAW";
        }
        return "RECHARGE";
    }

    private String maskHeadersJson(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return "{}";
        }
        Map<String, String> safe = new LinkedHashMap<>();
        headers.forEach((k, v) -> {
            String lower = k.toLowerCase();
            if (lower.contains("authorization") || lower.contains("cookie") || lower.contains("secret")) {
                safe.put(k, "****");
            } else {
                safe.put(k, v);
            }
        });
        try {
            return objectMapper.writeValueAsString(safe);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private static String asString(Object val) {
        return val == null ? "" : val.toString().trim();
    }

    private FinanceGatewayNotifyLogVO toVO(FinanceGatewayNotifyLog entity) {
        FinanceGatewayNotifyLogVO vo = new FinanceGatewayNotifyLogVO();
        vo.setId(entity.getId());
        vo.setNotifyId(entity.getNotifyId());
        vo.setBizType(entity.getBizType());
        vo.setChannelCode(entity.getChannelCode());
        vo.setOrderNo(entity.getOrderNo());
        vo.setThirdPartyOrderNo(entity.getThirdPartyOrderNo());
        vo.setClientIp(entity.getClientIp());
        vo.setRequestHeaders(entity.getRequestHeaders());
        vo.setRequestBody(entity.getRequestBody());
        vo.setVerifyStatus(entity.getVerifyStatus());
        vo.setProcessStatus(entity.getProcessStatus());
        vo.setErrorMsg(entity.getErrorMsg());
        vo.setResponseBody(entity.getResponseBody());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
