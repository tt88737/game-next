package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.ActTierConfigVO;
import com.gamenext.activity.dto.ActTierUpdateReq;
import com.gamenext.activity.dto.ActTurntableSlotVO;
import com.gamenext.activity.dto.TurntableSlotUpdateReq;
import com.gamenext.activity.entity.ActTierConfig;
import com.gamenext.activity.entity.ActTurntableSlot;
import com.gamenext.activity.mapper.ActTierConfigMapper;
import com.gamenext.activity.mapper.ActTurntableSlotMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ActivityRuleConfigService {

    private final ActTierConfigMapper tierConfigMapper;
    private final ActTurntableSlotMapper turntableSlotMapper;

    public List<ActTierConfigVO> listAdminTiers(String actCode) {
        LambdaQueryWrapper<ActTierConfig> wrapper = new LambdaQueryWrapper<ActTierConfig>()
                .eq(StringUtils.hasText(actCode), ActTierConfig::getActCode,
                        actCode == null ? null : actCode.trim().toUpperCase())
                .orderByAsc(ActTierConfig::getActCode)
                .orderByAsc(ActTierConfig::getTierNo);
        return tierConfigMapper.selectList(wrapper).stream().map(this::toTierVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateTier(Long id, ActTierUpdateReq req) {
        ActTierConfig existing = tierConfigMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "活动档位配置不存在");
        }
        if (req.getRewardAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "奖励金额不能为负数");
        }
        if (req.getThresholdAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "门槛金额不能为负数");
        }
        if (req.getStatus() != 0 && req.getStatus() != 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态仅支持 0 或 1");
        }
        existing.setTierName(req.getTierName().trim());
        existing.setThresholdAmount(req.getThresholdAmount().setScale(2, RoundingMode.HALF_UP));
        existing.setRewardAmount(req.getRewardAmount().setScale(2, RoundingMode.HALF_UP));
        existing.setStatus(req.getStatus());
        existing.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        tierConfigMapper.updateById(existing);
    }

    public List<ActTurntableSlotVO> listAdminTurntableSlots() {
        return turntableSlotMapper.selectList(
                new LambdaQueryWrapper<ActTurntableSlot>().orderByAsc(ActTurntableSlot::getSlotNo)
        ).stream().map(this::toSlotVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateTurntableSlot(Long id, TurntableSlotUpdateReq req) {
        ActTurntableSlot existing = turntableSlotMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "大转盘格子配置不存在");
        }
        if (req.getRewardAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "奖励金额不能为负数");
        }
        if (req.getWeight() < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "抽奖权重不能为负数");
        }
        if (req.getStatus() != 0 && req.getStatus() != 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态仅支持 0 或 1");
        }
        existing.setLabel(req.getLabel().trim());
        existing.setRewardAmount(req.getRewardAmount().setScale(2, RoundingMode.HALF_UP));
        existing.setWeight(req.getWeight());
        existing.setStatus(req.getStatus());
        existing.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        turntableSlotMapper.updateById(existing);
    }

    private ActTierConfigVO toTierVO(ActTierConfig c) {
        ActTierConfigVO vo = new ActTierConfigVO();
        vo.setId(c.getId());
        vo.setActCode(c.getActCode());
        vo.setTierNo(c.getTierNo());
        vo.setTierName(c.getTierName());
        vo.setThresholdAmount(c.getThresholdAmount());
        vo.setRewardAmount(c.getRewardAmount());
        vo.setStatus(c.getStatus());
        vo.setUpdateTime(c.getUpdateTime());
        return vo;
    }

    private ActTurntableSlotVO toSlotVO(ActTurntableSlot s) {
        ActTurntableSlotVO vo = new ActTurntableSlotVO();
        vo.setId(s.getId());
        vo.setSlotNo(s.getSlotNo());
        vo.setLabel(s.getLabel());
        vo.setRewardAmount(s.getRewardAmount());
        vo.setWeight(s.getWeight());
        vo.setStatus(s.getStatus());
        vo.setUpdateTime(s.getUpdateTime());
        return vo;
    }
}
