package com.gamenext.finance.service;

import com.gamenext.common.api.RechargeStatsDTO;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.api.WalletSnapshotDTO;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import com.gamenext.finance.mapper.FinanceWalletLedgerMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinanceWalletQueryService implements WalletQueryApi {

    private final FinanceWalletMapper walletMapper;
    private final FinanceRechargeOrderMapper rechargeOrderMapper;
    private final FinanceWalletLedgerMapper walletLedgerMapper;

    @Override
    public Map<Long, WalletSnapshotDTO> batchGetWallets(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        return walletMapper.selectBatchIds(distinctIds).stream()
                .collect(Collectors.toMap(
                        FinanceWallet::getUserId,
                        w -> new WalletSnapshotDTO(
                                w.getUserId(),
                                w.getBalance(),
                                w.getFrozenBalance(),
                                w.getRequiredTurnover()
                        )
                ));
    }

    @Override
    public RechargeStatsDTO getApprovedRechargeStats(Long userId, LocalDateTime dayStart, LocalDateTime dayEnd) {
        if (userId == null) {
            return new RechargeStatsDTO(BigDecimal.ZERO, BigDecimal.ZERO);
        }
        BigDecimal todayAmount = rechargeOrderMapper.sumApprovedAmountInRange(userId, dayStart, dayEnd);
        BigDecimal firstAmount = rechargeOrderMapper.selectFirstApprovedAmount(userId);
        return new RechargeStatsDTO(
                todayAmount == null ? BigDecimal.ZERO : todayAmount,
                firstAmount == null ? BigDecimal.ZERO : firstAmount
        );
    }

    @Override
    public LocalDateTime getFirstApprovedRechargeTime(Long userId) {
        if (userId == null) {
            return null;
        }
        return rechargeOrderMapper.selectFirstApprovedTime(userId);
    }

    @Override
    public Map<Long, BigDecimal> batchSumApprovedRecharge(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        List<com.gamenext.common.api.UserAmountDTO> rows = rechargeOrderMapper.batchSumApprovedAmount(distinctIds);
        Map<Long, BigDecimal> result = new java.util.HashMap<>();
        for (com.gamenext.common.api.UserAmountDTO row : rows) {
            if (row != null && row.getUserId() != null) {
                result.put(row.getUserId(), row.getTotalAmount() != null ? row.getTotalAmount() : BigDecimal.ZERO);
            }
        }
        return result;
    }

    @Override
    public BigDecimal sumApprovedRechargeByUsersBetween(Collection<Long> userIds, LocalDateTime startTime, LocalDateTime endTime) {
        if (userIds == null || userIds.isEmpty() || startTime == null || endTime == null) {
            return BigDecimal.ZERO;
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        BigDecimal sum = rechargeOrderMapper.sumApprovedAmountByUsersBetween(distinctIds, startTime, endTime);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    @Override
    public Map<Long, BigDecimal> batchSumBonusSince(LocalDateTime since) {
        if (since == null) {
            return Map.of();
        }
        List<com.gamenext.common.api.UserAmountDTO> rows = walletLedgerMapper.sumBonusSince(since);
        Map<Long, BigDecimal> result = new java.util.HashMap<>();
        for (com.gamenext.common.api.UserAmountDTO row : rows) {
            if (row != null && row.getUserId() != null) {
                result.put(row.getUserId(), row.getTotalAmount() != null ? row.getTotalAmount() : BigDecimal.ZERO);
            }
        }
        return result;
    }
}
