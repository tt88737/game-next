package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.member.dto.WakeupBatchReq;
import com.gamenext.member.dto.WakeupBatchResp;
import com.gamenext.member.dto.WakeupRadarItemVO;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MemberWakeupService {

    private final MemberUserMapper memberUserMapper;
    private final WalletMutationApi walletMutationApi;

    public PageResult<WakeupRadarItemVO> pageWakeupRadar(Integer inactiveDays,
                                                         Boolean onlyNeverRecharged,
                                                         BigDecimal minHistoryRecharge,
                                                         long pageNo,
                                                         long pageSize) {
        int safeDays = inactiveDays != null && inactiveDays >= 0 ? inactiveDays : 7;
        long safePage = Math.max(1L, pageNo);
        long safeSize = Math.min(100L, Math.max(1L, pageSize));

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime cutoffTime = now.minusDays(safeDays);

        IPage<WakeupRadarItemVO> page = memberUserMapper.selectWakeupRadarPage(
                new Page<>(safePage, safeSize),
                cutoffTime,
                onlyNeverRecharged,
                minHistoryRecharge
        );

        for (WakeupRadarItemVO item : page.getRecords()) {
            LocalDateTime activeTime = item.getLastLoginTime() != null ? item.getLastLoginTime() : item.getCreateTime();
            long days = activeTime != null ? Math.max(0L, Duration.between(activeTime, now).toDays()) : safeDays;
            item.setInactiveDays(days);
            if (item.getHistoryRecharge() == null) {
                item.setHistoryRecharge(BigDecimal.ZERO);
            }
            if (item.getBalance() == null) {
                item.setBalance(BigDecimal.ZERO);
            }
        }

        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public WakeupBatchResp wakeupBatch(WakeupBatchReq req) {
        List<Long> distinctUserIds = req.getUserIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (distinctUserIds.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择至少一位有效会员");
        }

        boolean sendMsg = Boolean.TRUE.equals(req.getSendSiteMessage());
        boolean sendBonus = req.getBonusAmount() != null && req.getBonusAmount().compareTo(BigDecimal.ZERO) > 0;
        if (!sendMsg && !sendBonus) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请至少选择发送站内信或发放唤醒彩金");
        }
        if (sendMsg && (!StringUtils.hasText(req.getMessageTitle()) || !StringUtils.hasText(req.getMessageContent()))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "发送站内信时标题和内容不能为空");
        }

        List<MemberUser> users = memberUserMapper.selectBatchIds(distinctUserIds);
        if (users.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "未找到目标会员");
        }

        BigDecimal multiplier = (req.getTurnoverMultiplier() != null && req.getTurnoverMultiplier().compareTo(BigDecimal.ZERO) >= 0)
                ? req.getTurnoverMultiplier()
                : BigDecimal.ONE;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int messageCount = 0;
        int bonusCount = 0;
        for (MemberUser user : users) {
            if (sendMsg) {
                memberUserMapper.insertSiteMessage(
                        user.getId(),
                        req.getMessageTitle().trim(),
                        req.getMessageContent().trim(),
                        now
                );
                messageCount++;
            }
            if (sendBonus) {
                String orderNo = "WKP" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
                walletMutationApi.creditBonus(
                        user.getId(),
                        "WAKEUP_BONUS",
                        orderNo,
                        req.getBonusAmount(),
                        multiplier,
                        "沉默会员唤醒彩金"
                );
                bonusCount++;
            }
        }

        return new WakeupBatchResp(users.size(), messageCount, bonusCount);
    }
}
