package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.finance.dto.FinancePayChannelVO;
import com.gamenext.finance.dto.PayChannelSaveReq;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.GatewayCryptoUtils;
import com.gamenext.finance.mapper.FinancePayChannelMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FinancePayChannelService {

    private static final Set<String> ALLOWED_TYPES = Set.of("BANK", "USDT", "FAST");
    private static final Set<String> ALLOWED_BIZ_SCENES = Set.of("RECHARGE", "WITHDRAW", "BOTH");
    private static final Set<String> ALLOWED_GATEWAYS = Set.of("OFFLINE", "MOCK", "HMAC_STANDARD");
    private static final BigDecimal MIN_ALLOWED_AMOUNT = BigDecimal.ONE;

    private final FinancePayChannelMapper payChannelMapper;

    public List<FinancePayChannelVO> listAdminChannels() {
        List<FinancePayChannel> list = payChannelMapper.selectList(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .orderByAsc(FinancePayChannel::getSortOrder)
                        .orderByAsc(FinancePayChannel::getId)
        );
        return list.stream().map(c -> toVO(c, true)).toList();
    }

    public List<FinancePayChannelVO> listEnabledH5Channels() {
        List<FinancePayChannel> list = payChannelMapper.selectList(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getStatus, 1)
                        .in(FinancePayChannel::getBizScene, List.of("RECHARGE", "BOTH"))
                        .orderByAsc(FinancePayChannel::getSortOrder)
                        .orderByAsc(FinancePayChannel::getId)
        );
        return list.stream().map(c -> toVO(c, false)).toList();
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
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        fillEntity(existing, req, now, existing.getGatewayConfigJson());
        try {
            payChannelMapper.updateById(existing);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "通道编码已存在");
        }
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
        if (StringUtils.hasText(req.getGatewayCode())
                && !ALLOWED_GATEWAYS.contains(req.getGatewayCode().trim().toUpperCase(Locale.ROOT))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "网关适配器仅支持 OFFLINE / MOCK / HMAC_STANDARD");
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
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        entity.setUpdateTime(now);
    }

    private FinancePayChannelVO toVO(FinancePayChannel c, boolean adminView) {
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
        vo.setSortOrder(c.getSortOrder());
        vo.setStatus(c.getStatus());
        vo.setRemark(c.getRemark());
        vo.setUpdateTime(c.getUpdateTime());
        if (adminView) {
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
