package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.LargePayoutDTO;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.BrushMonitorItemVO;
import com.gamenext.member.dto.LargePayoutVO;
import com.gamenext.member.dto.MemberBlacklistCreateReq;
import com.gamenext.member.dto.RiskPenaltyCreateReq;
import com.gamenext.member.dto.RiskPenaltyRecordVO;
import com.gamenext.member.entity.MemberLoginLog;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.entity.RiskPenaltyRecord;
import com.gamenext.member.mapper.MemberLoginLogMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import com.gamenext.member.mapper.RiskPenaltyRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MemberMonitoringService {

    private static final long HIGH_FREQ_ORDER_THRESHOLD = 10L;
    private static final BigDecimal HIGH_BONUS_THRESHOLD = new BigDecimal("100.00");

    private final MemberLoginLogMapper loginLogMapper;
    private final MemberUserMapper memberUserMapper;
    private final RiskPenaltyRecordMapper penaltyRecordMapper;
    private final MemberRiskService memberRiskService;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final WalletQueryApi walletQueryApi;
    private final WalletMutationApi walletMutationApi;

    public List<BrushMonitorItemVO> listBrushSuspects() {
        LocalDateTime since = LocalDateTime.now(ZoneOffset.UTC).minusDays(7);

        List<MemberLoginLog> logs = loginLogMapper.selectList(
                new LambdaQueryWrapper<MemberLoginLog>()
                        .isNotNull(MemberLoginLog::getLoginIp)
                        .ne(MemberLoginLog::getLoginIp, "")
                        .ge(MemberLoginLog::getCreatedAt, since)
                        .orderByDesc(MemberLoginLog::getId)
        );
        Map<String, Set<Long>> ipUserIds = new HashMap<>();
        Map<Long, String> userLatestIp = new HashMap<>();
        Map<Long, String> userNames = new HashMap<>();
        for (MemberLoginLog log : logs) {
            if (log.getUserId() == null || !StringUtils.hasText(log.getLoginIp())) {
                continue;
            }
            String ip = log.getLoginIp().trim();
            ipUserIds.computeIfAbsent(ip, k -> new HashSet<>()).add(log.getUserId());
            userLatestIp.putIfAbsent(log.getUserId(), ip);
            if (StringUtils.hasText(log.getUsername())) {
                userNames.putIfAbsent(log.getUserId(), log.getUsername());
            }
        }

        Set<Long> sameIpUsers = new HashSet<>();
        for (Set<Long> uids : ipUserIds.values()) {
            if (uids.size() > 1) {
                sameIpUsers.addAll(uids);
            }
        }

        Map<Long, Long> betCounts = gameStatsQueryApi.batchCountRecentBets(since);
        Map<Long, BigDecimal> bonusSums = walletQueryApi.batchSumBonusSince(since);

        Set<Long> suspectIds = new LinkedHashSet<>(sameIpUsers);
        for (Map.Entry<Long, Long> entry : betCounts.entrySet()) {
            if (entry.getValue() != null && entry.getValue() >= HIGH_FREQ_ORDER_THRESHOLD) {
                suspectIds.add(entry.getKey());
            }
        }
        for (Map.Entry<Long, BigDecimal> entry : bonusSums.entrySet()) {
            if (entry.getValue() != null && entry.getValue().compareTo(HIGH_BONUS_THRESHOLD) >= 0) {
                suspectIds.add(entry.getKey());
            }
        }
        if (suspectIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> missingNameIds = suspectIds.stream()
                .filter(id -> !userNames.containsKey(id))
                .toList();
        if (!missingNameIds.isEmpty()) {
            memberUserMapper.selectBatchIds(missingNameIds)
                    .forEach(u -> userNames.put(u.getId(), u.getAccount()));
        }

        List<BrushMonitorItemVO> result = new ArrayList<>();
        for (Long uid : suspectIds) {
            boolean isSameIp = sameIpUsers.contains(uid);
            long orderCount = betCounts.getOrDefault(uid, 0L);
            BigDecimal bonus = bonusSums.getOrDefault(uid, BigDecimal.ZERO);
            boolean isHighFreq = orderCount >= HIGH_FREQ_ORDER_THRESHOLD
                    || bonus.compareTo(HIGH_BONUS_THRESHOLD) >= 0;

            String riskTag;
            if (isSameIp && isHighFreq) {
                riskTag = "同IP多账号,高频刷单";
            } else if (isSameIp) {
                riskTag = "同IP多账号";
            } else {
                riskTag = "高频刷单/领奖";
            }

            result.add(new BrushMonitorItemVO(
                    uid,
                    userNames.getOrDefault(uid, ""),
                    userLatestIp.getOrDefault(uid, ""),
                    orderCount,
                    bonus,
                    riskTag
            ));
        }
        result.sort(Comparator.comparing(BrushMonitorItemVO::getTotalBonus, Comparator.reverseOrder())
                .thenComparing(BrushMonitorItemVO::getRecentOrderCount, Comparator.reverseOrder()));
        return result;
    }

    public List<LargePayoutVO> listLargePayouts(BigDecimal minAmount) {
        BigDecimal threshold = minAmount == null ? new BigDecimal("500") : minAmount;
        List<LargePayoutDTO> rows = gameStatsQueryApi.listLargePayouts(threshold, 100);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> userIds = rows.stream()
                .map(LargePayoutDTO::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> accountMap = userIds.isEmpty()
                ? Map.of()
                : memberUserMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(MemberUser::getId, MemberUser::getAccount, (a, b) -> a));

        return rows.stream()
                .map(r -> new LargePayoutVO(
                        r.getBetId(),
                        r.getUserId(),
                        accountMap.getOrDefault(r.getUserId(), ""),
                        r.getGameCode(),
                        r.getBetAmount(),
                        r.getPayoutAmount(),
                        r.getCreatedAt()
                ))
                .toList();
    }

    public PageResult<RiskPenaltyRecordVO> pagePenalties(long page, long size) {
        long safePage = Math.max(page, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);
        Page<RiskPenaltyRecord> pageResult = penaltyRecordMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<RiskPenaltyRecord>().orderByDesc(RiskPenaltyRecord::getId)
        );
        List<RiskPenaltyRecordVO> vos = pageResult.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(vos, pageResult.getTotal(), pageResult.getCurrent(), pageResult.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createPenalty(RiskPenaltyCreateReq req) {
        MemberUser user = memberUserMapper.selectById(req.getUserId());
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        BigDecimal amountDeducted = req.getAmountDeducted() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : req.getAmountDeducted().setScale(2, RoundingMode.HALF_UP);
        String penaltyType = req.getPenaltyType().trim().toUpperCase(Locale.ROOT);
        String reason = req.getReason() == null ? "" : req.getReason().trim();
        String operatorName = SecurityUtils.getCurrentAccount();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        RiskPenaltyRecord record = new RiskPenaltyRecord();
        record.setUserId(user.getId());
        record.setUsername(user.getAccount());
        record.setPenaltyType(penaltyType);
        record.setAmountDeducted(amountDeducted);
        record.setReason(reason);
        record.setOperatorName(operatorName);
        record.setCreatedAt(now);
        penaltyRecordMapper.insert(record);

        if (amountDeducted.compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.deductBalance(
                    user.getId(),
                    "RISK_PENALTY",
                    "PEN-" + record.getId(),
                    amountDeducted,
                    StringUtils.hasText(reason) ? "风控处罚扣款: " + reason : "风控处罚扣款"
            );
        }

        if ("FREEZE".equals(penaltyType) && !Integer.valueOf(0).equals(user.getStatus())) {
            user.setStatus(0);
            user.setUpdateTime(now);
            memberUserMapper.updateById(user);
        }

        if ("BLACKLIST".equals(penaltyType) || Boolean.TRUE.equals(req.getAddToBlacklist())) {
            MemberBlacklistCreateReq blacklistReq = new MemberBlacklistCreateReq();
            blacklistReq.setUserId(user.getId());
            blacklistReq.setBlockType("BETTING");
            blacklistReq.setReason(StringUtils.hasText(reason) ? reason : "风控监控处罚拉黑");
            memberRiskService.addBlacklist(blacklistReq);
        }

        return record.getId();
    }

    private RiskPenaltyRecordVO toVO(RiskPenaltyRecord entity) {
        RiskPenaltyRecordVO vo = new RiskPenaltyRecordVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setUsername(entity.getUsername());
        vo.setPenaltyType(entity.getPenaltyType());
        vo.setAmountDeducted(entity.getAmountDeducted());
        vo.setReason(entity.getReason());
        vo.setOperatorName(entity.getOperatorName());
        vo.setCreatedAt(entity.getCreatedAt());
        return vo;
    }
}
