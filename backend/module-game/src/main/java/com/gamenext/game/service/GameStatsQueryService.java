package com.gamenext.game.service;

import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.LargePayoutDTO;
import com.gamenext.common.api.UserAmountDTO;
import com.gamenext.game.mapper.GameLotteryBetMapper;
import com.gamenext.game.mapper.GameThirdRoundMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class GameStatsQueryService implements GameStatsQueryApi {

    private final GameLotteryBetMapper lotteryBetMapper;
    private final GameThirdRoundMapper thirdRoundMapper;

    @Override
    public BigDecimal getTotalValidBet(Long userId) {
        if (userId == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal lotteryBet = lotteryBetMapper.sumSettledRealBetByUserId(userId);
        BigDecimal thirdBet = thirdRoundMapper.sumSettledBetByUserId(userId);
        return (lotteryBet == null ? BigDecimal.ZERO : lotteryBet)
                .add(thirdBet == null ? BigDecimal.ZERO : thirdBet);
    }

    @Override
    public Map<Long, BigDecimal> batchGetTotalValidBet(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        Map<Long, BigDecimal> result = new HashMap<>();
        mergeBatchRows(result, lotteryBetMapper.batchSumSettledRealBet(distinctIds));
        mergeBatchRows(result, thirdRoundMapper.batchSumSettledBet(distinctIds));
        return result;
    }

    @Override
    public BigDecimal sumValidBetByUsersBetween(Collection<Long> userIds, LocalDateTime startTime, LocalDateTime endTime) {
        if (userIds == null || userIds.isEmpty() || startTime == null || endTime == null) {
            return BigDecimal.ZERO;
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        BigDecimal lotteryBet = lotteryBetMapper.sumSettledRealBetByUsersBetween(distinctIds, startTime, endTime);
        BigDecimal thirdBet = thirdRoundMapper.sumSettledBetByUsersBetween(distinctIds, startTime, endTime);
        return (lotteryBet == null ? BigDecimal.ZERO : lotteryBet)
                .add(thirdBet == null ? BigDecimal.ZERO : thirdBet);
    }

    private void mergeBatchRows(Map<Long, BigDecimal> target, List<com.gamenext.common.api.UserAmountDTO> rows) {
        if (rows == null) {
            return;
        }
        for (com.gamenext.common.api.UserAmountDTO row : rows) {
            if (row != null && row.getUserId() != null && row.getTotalAmount() != null) {
                target.merge(row.getUserId(), row.getTotalAmount(), BigDecimal::add);
            }
        }
    }

    @Override
    public BigDecimal getValidBetBetween(Long userId, LocalDateTime startTime, LocalDateTime endTime) {
        if (userId == null || startTime == null || endTime == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal lotteryBet = lotteryBetMapper.sumSettledRealBetBetween(userId, startTime, endTime);
        BigDecimal thirdBet = thirdRoundMapper.sumSettledBetBetween(userId, startTime, endTime);
        return (lotteryBet == null ? BigDecimal.ZERO : lotteryBet)
                .add(thirdBet == null ? BigDecimal.ZERO : thirdBet);
    }

    @Override
    public BigDecimal getTotalWinBetween(Long userId, LocalDateTime startTime, LocalDateTime endTime) {
        if (userId == null || startTime == null || endTime == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal lotteryWin = lotteryBetMapper.sumSettledWinBetween(userId, startTime, endTime);
        BigDecimal thirdWin = thirdRoundMapper.sumSettledWinBetween(userId, startTime, endTime);
        return (lotteryWin == null ? BigDecimal.ZERO : lotteryWin)
                .add(thirdWin == null ? BigDecimal.ZERO : thirdWin);
    }

    @Override
    public List<LargePayoutDTO> listLargePayouts(BigDecimal minAmount, int limit) {
        BigDecimal threshold = minAmount == null ? new BigDecimal("500") : minAmount;
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        List<LargePayoutDTO> merged = new ArrayList<>();
        List<LargePayoutDTO> lotteryRows = lotteryBetMapper.selectLargePayouts(threshold, safeLimit);
        if (lotteryRows != null) {
            merged.addAll(lotteryRows);
        }
        List<LargePayoutDTO> thirdRows = thirdRoundMapper.selectLargePayouts(threshold, safeLimit);
        if (thirdRows != null) {
            merged.addAll(thirdRows);
        }
        merged.sort(Comparator.comparing(LargePayoutDTO::getPayoutAmount, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(LargePayoutDTO::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return merged.size() > safeLimit ? merged.subList(0, safeLimit) : merged;
    }

    @Override
    public Map<Long, Long> batchCountRecentBets(LocalDateTime since) {
        if (since == null) {
            return Map.of();
        }
        Map<Long, Long> result = new HashMap<>();
        mergeCountRows(result, lotteryBetMapper.countRecentBets(since));
        mergeCountRows(result, thirdRoundMapper.countRecentBets(since));
        return result;
    }

    private void mergeCountRows(Map<Long, Long> target, List<UserAmountDTO> rows) {
        if (rows == null) {
            return;
        }
        for (UserAmountDTO row : rows) {
            if (row != null && row.getUserId() != null && row.getTotalAmount() != null) {
                target.merge(row.getUserId(), row.getTotalAmount().longValue(), Long::sum);
            }
        }
    }

    @Override
    public List<UserAmountDTO> listValidBetRankingBetween(LocalDateTime startTime, LocalDateTime endTime, int limit) {
        if (startTime == null || endTime == null) {
            return List.of();
        }
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        Map<Long, BigDecimal> merged = new HashMap<>();
        mergeBatchRows(merged, lotteryBetMapper.sumSettledRealBetGroupByUserBetween(startTime, endTime));
        mergeBatchRows(merged, thirdRoundMapper.sumSettledBetGroupByUserBetween(startTime, endTime));
        return merged.entrySet().stream()
                .filter(e -> e.getValue() != null && e.getValue().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Map.Entry.<Long, BigDecimal>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(safeLimit)
                .map(e -> new UserAmountDTO(e.getKey(), e.getValue()))
                .toList();
    }
}
