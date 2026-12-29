package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.OpsChannelSaveReq;
import com.gamenext.system.dto.OpsChannelVO;
import com.gamenext.system.entity.OpsChannel;
import com.gamenext.system.mapper.OpsChannelMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OpsChannelService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final OpsChannelMapper opsChannelMapper;

    public List<OpsChannelVO> listAll(String keyword, String channelCode, String channelName, Integer status) {
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        List<OpsChannel> channels = opsChannelMapper.selectList(
                new LambdaQueryWrapper<OpsChannel>()
                        .and(kw != null, w -> w.like(OpsChannel::getChannelCode, kw)
                                .or().like(OpsChannel::getChannelName, kw))
                        .like(StringUtils.hasText(channelCode), OpsChannel::getChannelCode,
                                channelCode == null ? null : channelCode.trim())
                        .like(StringUtils.hasText(channelName), OpsChannel::getChannelName,
                                channelName == null ? null : channelName.trim())
                        .eq(status != null, OpsChannel::getStatus, status)
                        .orderByAsc(OpsChannel::getId)
        );
        if (channels.isEmpty()) {
            return List.of();
        }

        Map<String, Long> registerMap = new HashMap<>();
        for (OpsChannelMapper.ChannelRegisterRow row : opsChannelMapper.countRegistersByChannel()) {
            registerMap.put(row.getChannelCode(), row.getRegisterCount() == null ? 0L : row.getRegisterCount());
        }

        Map<String, BigDecimal> rechargeMap = new HashMap<>();
        for (OpsChannelMapper.ChannelRechargeRow row : opsChannelMapper.sumRechargeByChannel()) {
            rechargeMap.put(row.getChannelCode(), row.getRechargeTotal() == null ? BigDecimal.ZERO : row.getRechargeTotal());
        }

        return channels.stream().map(c -> toVO(c, registerMap, rechargeMap)).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(OpsChannelSaveReq req) {
        String code = req.getChannelCode().trim();
        String name = req.getChannelName().trim();
        String domainUrl = req.getDomainUrl() == null ? "" : req.getDomainUrl().trim();
        BigDecimal adCost = req.getAdCost() == null ? BigDecimal.ZERO : req.getAdCost().setScale(2, RoundingMode.HALF_UP);
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (req.getId() != null && req.getId() > 0) {
            OpsChannel existing = opsChannelMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "推广渠道不存在");
            }
            existing.setChannelCode(code);
            existing.setChannelName(name);
            existing.setDomainUrl(domainUrl);
            existing.setAdCost(adCost);
            existing.setStatus(status);
            existing.setUpdatedAt(now);
            try {
                opsChannelMapper.updateById(existing);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "渠道编码已存在");
            }
            return existing.getId();
        }

        OpsChannel entity = new OpsChannel();
        entity.setChannelCode(code);
        entity.setChannelName(name);
        entity.setDomainUrl(domainUrl);
        entity.setAdCost(adCost);
        entity.setStatus(status);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            opsChannelMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "渠道编码已存在");
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        OpsChannel existing = opsChannelMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "推广渠道不存在");
        }
        long boundMembers = opsChannelMapper.countMembersByChannelCode(existing.getChannelCode());
        if (boundMembers > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "已有会员绑定该渠道，仅支持停用，不可物理删除");
        }
        opsChannelMapper.deleteById(id);
    }

    private OpsChannelVO toVO(OpsChannel c, Map<String, Long> registerMap, Map<String, BigDecimal> rechargeMap) {
        OpsChannelVO vo = new OpsChannelVO();
        vo.setId(c.getId());
        vo.setChannelCode(c.getChannelCode());
        vo.setChannelName(c.getChannelName());
        vo.setDomainUrl(c.getDomainUrl());
        BigDecimal adCost = c.getAdCost() == null ? BigDecimal.ZERO : c.getAdCost();
        vo.setAdCost(adCost);
        vo.setStatus(c.getStatus());

        long regCount = registerMap.getOrDefault(c.getChannelCode(), 0L);
        BigDecimal rechargeTotal = rechargeMap.getOrDefault(c.getChannelCode(), BigDecimal.ZERO);
        vo.setRegisterCount(regCount);
        vo.setRechargeTotal(rechargeTotal);

        if (adCost.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal roi = rechargeTotal.subtract(adCost)
                    .divide(adCost, 4, RoundingMode.HALF_UP)
                    .multiply(HUNDRED)
                    .setScale(2, RoundingMode.HALF_UP);
            vo.setRoiPercent(roi);
        } else {
            vo.setRoiPercent(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
        vo.setCreatedAt(c.getCreatedAt());
        return vo;
    }
}
