package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.audit.ConfigRollbackHandler;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.finance.dto.ChannelCircuitConfigDTO;
import com.gamenext.finance.dto.FinancePayChannelVO;
import com.gamenext.finance.dto.PayChannelSaveReq;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.ConfigurableLegacyPaymentGatewayAdapter;
import com.gamenext.finance.gateway.GatewayCryptoUtils;
import com.gamenext.finance.gateway.LegacyPaymentProfileRegistry;
import com.gamenext.finance.mapper.FinancePayChannelMapper;
import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinancePayChannelService implements ConfigRollbackHandler {

    private static final Set<String> ALLOWED_TYPES = Set.of("BANK", "USDT", "FAST");
    private static final Set<String> ALLOWED_BIZ_SCENES = Set.of("RECHARGE", "WITHDRAW", "BOTH");
    private static final Set<String> ALLOWED_GATEWAYS = Set.of(
            "OFFLINE", "MOCK", "HMAC_STANDARD", ConfigurableLegacyPaymentGatewayAdapter.GATEWAY_CODE
    );
    private static final BigDecimal MIN_ALLOWED_AMOUNT = BigDecimal.ONE;
    private static final int DEFAULT_CIRCUIT_MINUTES = 15;

    private final FinancePayChannelMapper payChannelMapper;
    private final FinanceRechargeOrderMapper rechargeOrderMapper;
    private final LegacyPaymentProfileRegistry legacyProfileRegistry;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysConfigMutationApi sysConfigMutationApi;
    private final ObjectMapper objectMapper;

    public List<FinancePayChannelVO> listAdminChannels() {
        List<FinancePayChannel> list = payChannelMapper.selectList(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .orderByAsc(FinancePayChannel::getSortOrder)
                        .orderByAsc(FinancePayChannel::getId)
        );
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Map<Long, Double> rateMap = loadRecentSuccessRates(now);
        return list.stream().map(c -> toVO(c, true, now, rateMap.getOrDefault(c.getId(), 100.0))).toList();
    }

    public List<FinancePayChannelVO> listEnabledH5Channels() {
        List<FinancePayChannel> list = payChannelMapper.selectList(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getStatus, 1)
                        .in(FinancePayChannel::getBizScene, List.of("RECHARGE", "BOTH"))
                        .orderByAsc(FinancePayChannel::getSortOrder)
                        .orderByAsc(FinancePayChannel::getId)
        );
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return list.stream().map(c -> toVO(c, false, now, null)).toList();
    }

    private Map<Long, Double> loadRecentSuccessRates(LocalDateTime now) {
        List<FinanceRechargeOrderMapper.ChannelOrderStats> stats =
                rechargeOrderMapper.countRecentChannelStats(now.minusHours(24));
        if (stats == null || stats.isEmpty()) {
            return Collections.emptyMap();
        }
        return stats.stream().collect(Collectors.toMap(
                FinanceRechargeOrderMapper.ChannelOrderStats::getChannelId,
                s -> {
                    long total = s.getTotalCount() == null ? 0L : s.getTotalCount();
                    if (total <= 0L) {
                        return 100.0;
                    }
                    long success = s.getSuccessCount() == null ? 0L : s.getSuccessCount();
                    double rate = (success * 100.0) / total;
                    return Math.round(rate * 10.0) / 10.0;
                },
                (a, b) -> a
        ));
    }

    public FinancePayChannel findById(Long id) {
        return id == null ? null : payChannelMapper.selectById(id);
    }

    public FinancePayChannel findByNameOrCode(String channelKey) {
        if (!StringUtils.hasText(channelKey)) {
            return null;
        }
        String key = channelKey.trim();
        return payChannelMapper.selectOne(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getChannelCode, key.toUpperCase(Locale.ROOT))
                        .or()
                        .eq(FinancePayChannel::getChannelName, key)
                        .last("LIMIT 1")
        );
    }

    public FinancePayChannel findByCode(String channelCode) {
        if (!StringUtils.hasText(channelCode)) {
            return null;
        }
        return payChannelMapper.selectOne(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getChannelCode, channelCode.trim().toUpperCase(Locale.ROOT))
                        .last("LIMIT 1")
        );
    }

    public FinancePayChannel findDefaultWithdrawGatewayChannel() {
        return payChannelMapper.selectOne(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getStatus, 1)
                        .in(FinancePayChannel::getBizScene, List.of("WITHDRAW", "BOTH"))
                        .ne(FinancePayChannel::getGatewayCode, "OFFLINE")
                        .orderByAsc(FinancePayChannel::getSortOrder)
                        .orderByAsc(FinancePayChannel::getId)
                        .last("LIMIT 1")
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createChannel(PayChannelSaveReq req) {
        validateReq(req);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        FinancePayChannel entity = new FinancePayChannel();
        fillEntity(entity, req, now, null);
        entity.setConsecutiveFails(0);
        entity.setCreateTime(now);
        try {
            payChannelMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "通道编码已存在");
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateChannel(Long id, PayChannelSaveReq req) {
        FinancePayChannel existing = payChannelMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "支付通道不存在");
        }
        validateReq(req);
        String beforeJson = snapshotChannel(existing);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        fillEntity(existing, req, now, existing.getGatewayConfigJson());
        try {
            payChannelMapper.updateById(existing);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "通道编码已存在");
        }
        AuditSnapshotContext.record("PAY_CHANNEL", String.valueOf(id), beforeJson, snapshotChannel(existing));
    }

    @Transactional(rollbackFor = Exception.class)
    public void resetCircuit(Long id) {
        FinancePayChannel existing = payChannelMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "支付通道不存在");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LambdaUpdateWrapper<FinancePayChannel> uw = new LambdaUpdateWrapper<FinancePayChannel>()
                .eq(FinancePayChannel::getId, id)
                .set(FinancePayChannel::getConsecutiveFails, 0)
                .set(FinancePayChannel::getCircuitOpenUntil, null)
                .set(FinancePayChannel::getUpdateTime, now);
        if (existing.getDegradedFromWeight() != null) {
            uw.set(FinancePayChannel::getWeight, existing.getDegradedFromWeight())
              .set(FinancePayChannel::getDegradedFromWeight, null);
        }
        payChannelMapper.update(null, uw);
    }

    public ChannelCircuitConfigDTO getCircuitConfig() {
        String enabledStr = sysConfigQueryApi.getString("pay_channel_circuit_1h_enabled", "1");
        String tgEnabledStr = sysConfigQueryApi.getString("pay_channel_circuit_tg_alert_enabled", "1");
        return ChannelCircuitConfigDTO.builder()
                .enabled("1".equals(enabledStr) || "true".equalsIgnoreCase(enabledStr))
                .minRate(sysConfigQueryApi.getDecimal("pay_channel_circuit_1h_min_rate", new BigDecimal("60.00")))
                .minSamples(sysConfigQueryApi.getDecimal("pay_channel_circuit_1h_min_samples", new BigDecimal("10")).intValue())
                .cooldownMinutes(sysConfigQueryApi.getDecimal("pay_channel_circuit_1h_cooldown_minutes", new BigDecimal("30")).intValue())
                .tgAlertEnabled("1".equals(tgEnabledStr) || "true".equalsIgnoreCase(tgEnabledStr))
                .tgChatId(sysConfigQueryApi.getString("pay_channel_circuit_tg_chat_id", ""))
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public ChannelCircuitConfigDTO updateCircuitConfig(ChannelCircuitConfigDTO req) {
        if (req == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "配置内容不能为空");
        }
        BigDecimal minRate = req.getMinRate() == null ? new BigDecimal("60.00") : req.getMinRate().setScale(2, RoundingMode.HALF_UP);
        if (minRate.compareTo(BigDecimal.ONE) < 0 || minRate.compareTo(new BigDecimal("100")) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "最低成功率阈值须在 1~100 之间");
        }
        int minSamples = req.getMinSamples() == null ? 10 : req.getMinSamples();
        if (minSamples < 1 || minSamples > 10000) {
            throw new BizException(ErrorCode.PARAM_ERROR, "最小样本量须在 1~10000 之间");
        }
        int cooldown = req.getCooldownMinutes() == null ? 30 : req.getCooldownMinutes();
        if (cooldown < 1 || cooldown > 1440) {
            throw new BizException(ErrorCode.PARAM_ERROR, "告警冷却时间须在 1~1440 分钟之间");
        }
        String chatId = req.getTgChatId() == null ? "" : req.getTgChatId().trim();
        if (chatId.length() > 64) {
            throw new BizException(ErrorCode.PARAM_ERROR, "TG ChatID 长度不能超过 64");
        }

        ChannelCircuitConfigDTO beforeCfg = getCircuitConfig();
        sysConfigMutationApi.upsertValue("pay_channel_circuit_1h_enabled", "支付通道1h熔断巡检是否启用",
                Boolean.TRUE.equals(req.getEnabled()) ? "1" : "0", "finance", "1-启用，0-关闭");
        sysConfigMutationApi.upsertValue("pay_channel_circuit_1h_min_rate", "支付通道1h熔断最低成功率阈值(%)",
                minRate.toPlainString(), "finance", "低于此百分比触发降权与熔断");
        sysConfigMutationApi.upsertValue("pay_channel_circuit_1h_min_samples", "支付通道1h熔断最小样本量",
                String.valueOf(minSamples), "finance", "1h内订单量低于该值不触发熔断");
        sysConfigMutationApi.upsertValue("pay_channel_circuit_1h_cooldown_minutes", "支付通道1h熔断告警冷却分钟数",
                String.valueOf(cooldown), "finance", "冷却期内不重复发送TG告警");
        sysConfigMutationApi.upsertValue("pay_channel_circuit_tg_alert_enabled", "支付通道熔断TG告警开关",
                Boolean.TRUE.equals(req.getTgAlertEnabled()) ? "1" : "0", "finance", "1-启用，0-关闭");
        sysConfigMutationApi.upsertValue("pay_channel_circuit_tg_chat_id", "支付通道熔断TG告警群ChatID",
                chatId, "finance", "留空则仅记录日志不外发");
        ChannelCircuitConfigDTO afterCfg = getCircuitConfig();
        AuditSnapshotContext.record(
                "PAY_CHANNEL",
                "CIRCUIT_CONFIG",
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, beforeCfg),
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, afterCfg)
        );
        return afterCfg;
    }

    @Override
    public String targetType() {
        return "PAY_CHANNEL";
    }

    @Override
    public String captureSnapshot(String targetId) {
        if ("CIRCUIT_CONFIG".equalsIgnoreCase(targetId)) {
            return AuditSnapshotSanitizer.sanitizeToJson(objectMapper, getCircuitConfig());
        }
        Long id = parseChannelId(targetId);
        FinancePayChannel channel = payChannelMapper.selectById(id);
        return channel == null ? null : snapshotChannel(channel);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RollbackResult rollback(String targetId, String beforeJson) {
        if ("CIRCUIT_CONFIG".equalsIgnoreCase(targetId)) {
            String current = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, getCircuitConfig());
            try {
                ChannelCircuitConfigDTO target = objectMapper.readValue(beforeJson, ChannelCircuitConfigDTO.class);
                ChannelCircuitConfigDTO after = updateCircuitConfig(target);
                return new RollbackResult(current, AuditSnapshotSanitizer.sanitizeToJson(objectMapper, after), List.of());
            } catch (BizException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new BizException(ErrorCode.BIZ_ERROR, "解析熔断配置快照失败: " + ex.getMessage());
            }
        }
        Long id = parseChannelId(targetId);
        FinancePayChannel existing = payChannelMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "支付通道不存在");
        }
        String current = snapshotChannel(existing);
        List<String> preservedSecretFields = new ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(beforeJson);
            if (node.hasNonNull("channelCode")) existing.setChannelCode(node.get("channelCode").asText());
            if (node.hasNonNull("channelName")) existing.setChannelName(node.get("channelName").asText());
            if (node.hasNonNull("channelType")) existing.setChannelType(node.get("channelType").asText());
            if (node.hasNonNull("bizScene")) existing.setBizScene(node.get("bizScene").asText());
            if (node.hasNonNull("gatewayCode")) existing.setGatewayCode(node.get("gatewayCode").asText());
            if (node.hasNonNull("currency")) existing.setCurrency(node.get("currency").asText());
            if (node.hasNonNull("merchantId")) existing.setMerchantId(node.get("merchantId").asText());
            if (node.hasNonNull("apiBaseUrl")) existing.setApiBaseUrl(node.get("apiBaseUrl").asText());
            if (node.hasNonNull("notifyUrl")) existing.setNotifyUrl(node.get("notifyUrl").asText());
            if (node.hasNonNull("returnUrl")) existing.setReturnUrl(node.get("returnUrl").asText());
            if (node.hasNonNull("ipWhitelist")) existing.setIpWhitelist(node.get("ipWhitelist").asText());
            if (node.hasNonNull("accountName")) existing.setAccountName(node.get("accountName").asText());
            if (node.hasNonNull("accountNo")) existing.setAccountNo(node.get("accountNo").asText());
            if (node.hasNonNull("minAmount")) existing.setMinAmount(node.get("minAmount").decimalValue());
            if (node.hasNonNull("maxAmount")) existing.setMaxAmount(node.get("maxAmount").decimalValue());
            if (node.hasNonNull("bonusRate")) existing.setBonusRate(node.get("bonusRate").decimalValue());
            if (node.hasNonNull("feeRate")) existing.setFeeRate(node.get("feeRate").decimalValue());
            if (node.hasNonNull("fixedFee")) existing.setFixedFee(node.get("fixedFee").decimalValue());
            if (node.hasNonNull("dailyLimit")) existing.setDailyLimit(node.get("dailyLimit").decimalValue());
            if (node.hasNonNull("weight")) existing.setWeight(node.get("weight").intValue());
            if (node.hasNonNull("failThreshold")) existing.setFailThreshold(node.get("failThreshold").intValue());
            if (node.hasNonNull("bonusTiersJson")) existing.setBonusTiersJson(node.get("bonusTiersJson").asText());
            if (node.hasNonNull("sortOrder")) existing.setSortOrder(node.get("sortOrder").intValue());
            if (node.hasNonNull("status")) existing.setStatus(node.get("status").intValue());
            if (node.hasNonNull("remark")) existing.setRemark(node.get("remark").asText());
            if (node.hasNonNull("gatewayConfigJson")) {
                String merged = AuditSnapshotSanitizer.mergeJsonStringPreservingSecrets(
                        objectMapper,
                        existing.getGatewayConfigJson(),
                        node.get("gatewayConfigJson").asText(),
                        "gatewayConfigJson",
                        preservedSecretFields
                );
                existing.setGatewayConfigJson(merged);
            }
            existing.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            payChannelMapper.updateById(existing);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "解析支付通道快照失败: " + ex.getMessage());
        }
        return new RollbackResult(current, snapshotChannel(existing), preservedSecretFields);
    }

    private Long parseChannelId(String targetId) {
        try {
            return Long.parseLong(targetId.trim());
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法支付通道 ID: " + targetId);
        }
    }

    private String snapshotChannel(FinancePayChannel c) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", c.getId());
        map.put("channelCode", c.getChannelCode());
        map.put("channelName", c.getChannelName());
        map.put("channelType", c.getChannelType());
        map.put("bizScene", c.getBizScene());
        map.put("gatewayCode", c.getGatewayCode());
        map.put("currency", c.getCurrency());
        map.put("merchantId", c.getMerchantId());
        map.put("apiBaseUrl", c.getApiBaseUrl());
        map.put("gatewayConfigJson", AuditSnapshotSanitizer.sanitizeJsonString(objectMapper, c.getGatewayConfigJson()));
        map.put("notifyUrl", c.getNotifyUrl());
        map.put("returnUrl", c.getReturnUrl());
        map.put("ipWhitelist", c.getIpWhitelist());
        map.put("accountName", c.getAccountName());
        map.put("accountNo", c.getAccountNo());
        map.put("minAmount", c.getMinAmount());
        map.put("maxAmount", c.getMaxAmount());
        map.put("bonusRate", c.getBonusRate());
        map.put("feeRate", c.getFeeRate());
        map.put("fixedFee", c.getFixedFee());
        map.put("dailyLimit", c.getDailyLimit());
        map.put("weight", c.getWeight());
        map.put("failThreshold", c.getFailThreshold());
        map.put("bonusTiersJson", c.getBonusTiersJson());
        map.put("sortOrder", c.getSortOrder());
        map.put("status", c.getStatus());
        map.put("remark", c.getRemark());
        return AuditSnapshotSanitizer.sanitizeToJson(objectMapper, map);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordChannelFailure(Long channelId) {
        if (channelId == null) {
            return;
        }
        FinancePayChannel channel = payChannelMapper.selectById(channelId);
        if (channel == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int fails = (channel.getConsecutiveFails() == null ? 0 : channel.getConsecutiveFails()) + 1;
        int threshold = channel.getFailThreshold() == null ? 5 : channel.getFailThreshold();
        LocalDateTime openUntil = channel.getCircuitOpenUntil();
        if (threshold > 0 && fails >= threshold) {
            openUntil = now.plusMinutes(DEFAULT_CIRCUIT_MINUTES);
        }
        payChannelMapper.update(
                null,
                new LambdaUpdateWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getId, channelId)
                        .set(FinancePayChannel::getConsecutiveFails, fails)
                        .set(FinancePayChannel::getCircuitOpenUntil, openUntil)
                        .set(FinancePayChannel::getUpdateTime, now)
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void resetChannelFailures(Long channelId) {
        if (channelId == null) {
            return;
        }
        FinancePayChannel channel = payChannelMapper.selectById(channelId);
        if (channel == null) {
            return;
        }
        boolean hasFails = channel.getConsecutiveFails() != null && channel.getConsecutiveFails() > 0;
        boolean hasCircuit = channel.getCircuitOpenUntil() != null;
        if (!hasFails && !hasCircuit) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        payChannelMapper.update(
                null,
                new LambdaUpdateWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getId, channelId)
                        .set(FinancePayChannel::getConsecutiveFails, 0)
                        .set(FinancePayChannel::getCircuitOpenUntil, null)
                        .set(FinancePayChannel::getUpdateTime, now)
        );
    }

    private void validateReq(PayChannelSaveReq req) {
        String type = req.getChannelType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "通道类型仅支持 BANK / USDT / FAST");
        }
        if (StringUtils.hasText(req.getBizScene())
                && !ALLOWED_BIZ_SCENES.contains(req.getBizScene().trim().toUpperCase(Locale.ROOT))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "业务场景仅支持 RECHARGE / WITHDRAW / BOTH");
        }
        if (StringUtils.hasText(req.getGatewayCode())) {
            String gw = req.getGatewayCode().trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_GATEWAYS.contains(gw) && !legacyProfileRegistry.contains(gw)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "不支持的网关适配器: " + gw);
            }
        }
        if (req.getMinAmount().compareTo(MIN_ALLOWED_AMOUNT) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单笔最小金额不能小于 1");
        }
        if (req.getMinAmount().compareTo(req.getMaxAmount()) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单笔最小金额不能大于单笔最大金额");
        }
        if (req.getBonusRate().compareTo(BigDecimal.ZERO) < 0 || req.getBonusRate().compareTo(BigDecimal.ONE) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "赠送比例必须在 0 到 1 之间");
        }
        if (req.getStatus() != 0 && req.getStatus() != 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态仅支持 0 或 1");
        }
    }

    private void fillEntity(FinancePayChannel entity,
                            PayChannelSaveReq req,
                            LocalDateTime now,
                            String existingConfigJson) {
        entity.setChannelCode(req.getChannelCode().trim().toUpperCase(Locale.ROOT));
        entity.setChannelName(req.getChannelName().trim());
        entity.setChannelType(req.getChannelType().trim().toUpperCase(Locale.ROOT));
        entity.setBizScene(StringUtils.hasText(req.getBizScene())
                ? req.getBizScene().trim().toUpperCase(Locale.ROOT)
                : "RECHARGE");
        entity.setGatewayCode(StringUtils.hasText(req.getGatewayCode())
                ? req.getGatewayCode().trim().toUpperCase(Locale.ROOT)
                : "OFFLINE");
        entity.setCurrency(StringUtils.hasText(req.getCurrency())
                ? req.getCurrency().trim().toUpperCase(Locale.ROOT)
                : "CNY");
        entity.setMerchantId(req.getMerchantId() == null ? "" : req.getMerchantId().trim());
        entity.setApiBaseUrl(req.getApiBaseUrl() == null ? "" : req.getApiBaseUrl().trim());
        entity.setGatewayConfigJson(existingConfigJson == null
                ? (req.getGatewayConfigJson() == null ? "" : req.getGatewayConfigJson().trim())
                : GatewayCryptoUtils.mergeConfigJson(existingConfigJson, req.getGatewayConfigJson()));
        entity.setNotifyUrl(req.getNotifyUrl() == null ? "" : req.getNotifyUrl().trim());
        entity.setReturnUrl(req.getReturnUrl() == null ? "" : req.getReturnUrl().trim());
        entity.setIpWhitelist(req.getIpWhitelist() == null ? "" : req.getIpWhitelist().trim());
        entity.setAccountName(req.getAccountName() == null ? "" : req.getAccountName().trim());
        entity.setAccountNo(req.getAccountNo() == null ? "" : req.getAccountNo().trim());
        entity.setMinAmount(req.getMinAmount().setScale(2, RoundingMode.HALF_UP));
        entity.setMaxAmount(req.getMaxAmount().setScale(2, RoundingMode.HALF_UP));
        entity.setBonusRate(req.getBonusRate().setScale(4, RoundingMode.HALF_UP));
        entity.setFeeRate(req.getFeeRate() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : req.getFeeRate().setScale(4, RoundingMode.HALF_UP));
        entity.setFixedFee(req.getFixedFee() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : req.getFixedFee().setScale(4, RoundingMode.HALF_UP));
        entity.setDailyLimit(req.getDailyLimit() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : req.getDailyLimit().setScale(2, RoundingMode.HALF_UP));
        if (req.getWeight() != null) {
            entity.setWeight(req.getWeight());
        } else if (entity.getWeight() == null) {
            entity.setWeight(100);
        }
        if (req.getFailThreshold() != null) {
            entity.setFailThreshold(req.getFailThreshold());
        } else if (entity.getFailThreshold() == null) {
            entity.setFailThreshold(5);
        }
        if (req.getBonusTiersJson() != null) {
            entity.setBonusTiersJson(req.getBonusTiersJson().trim());
        } else if (entity.getBonusTiersJson() == null) {
            entity.setBonusTiersJson("");
        }
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        entity.setUpdateTime(now);
    }

    private FinancePayChannelVO toVO(FinancePayChannel c, boolean adminView, LocalDateTime now, Double successRate24h) {
        FinancePayChannelVO vo = new FinancePayChannelVO();
        vo.setId(c.getId());
        vo.setChannelCode(c.getChannelCode());
        vo.setChannelName(c.getChannelName());
        vo.setChannelType(c.getChannelType());
        vo.setBizScene(c.getBizScene());
        vo.setGatewayCode(c.getGatewayCode());
        vo.setCurrency(c.getCurrency());
        vo.setAccountName(c.getAccountName());
        vo.setAccountNo(c.getAccountNo());
        vo.setMinAmount(c.getMinAmount());
        vo.setMaxAmount(c.getMaxAmount());
        vo.setBonusRate(c.getBonusRate());
        vo.setFeeRate(c.getFeeRate());
        vo.setFixedFee(c.getFixedFee());
        vo.setDailyLimit(c.getDailyLimit());
        vo.setWeight(c.getWeight() != null ? c.getWeight() : 100);
        vo.setFailThreshold(c.getFailThreshold() != null ? c.getFailThreshold() : 5);
        vo.setConsecutiveFails(c.getConsecutiveFails() != null ? c.getConsecutiveFails() : 0);
        vo.setCircuitOpenUntil(c.getCircuitOpenUntil());
        vo.setSuccessRate1h(c.getSuccessRate1h());
        vo.setDegradedFromWeight(c.getDegradedFromWeight());
        vo.setLastAlertAt(c.getLastAlertAt());
        vo.setBonusTiersJson(c.getBonusTiersJson() != null ? c.getBonusTiersJson() : "");
        vo.setCircuitOpen(c.getCircuitOpenUntil() != null && c.getCircuitOpenUntil().isAfter(now));
        vo.setSortOrder(c.getSortOrder());
        vo.setStatus(c.getStatus());
        vo.setRemark(c.getRemark());
        vo.setUpdateTime(c.getUpdateTime());
        if (adminView) {
            vo.setSuccessRate24h(successRate24h != null ? successRate24h : 100.0);
            vo.setMerchantId(c.getMerchantId());
            vo.setApiBaseUrl(c.getApiBaseUrl());
            vo.setGatewayConfigJson(GatewayCryptoUtils.maskConfigJson(c.getGatewayConfigJson()));
            vo.setNotifyUrl(c.getNotifyUrl());
            vo.setReturnUrl(c.getReturnUrl());
            vo.setIpWhitelist(c.getIpWhitelist());
        }
        return vo;
    }
}
