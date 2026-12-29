package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.gamenext.activity.entity.ActChampionship;
import com.gamenext.activity.entity.ActChampionshipEntry;
import com.gamenext.activity.mapper.ActChampionshipEntryMapper;
import com.gamenext.activity.mapper.ActChampionshipMapper;
import com.gamenext.common.api.WalletMutationApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 锦标赛到期自动结算与按名次派奖调度器。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChampionshipSyncScheduler {

    private static final BigDecimal[] RATIO_TOP1 = {BigDecimal.ONE};
    private static final BigDecimal[] RATIO_TOP2 = {new BigDecimal("0.60"), new BigDecimal("0.40")};
    private static final BigDecimal[] RATIO_TOP3 = {new BigDecimal("0.50"), new BigDecimal("0.30"), new BigDecimal("0.20")};

    private final ActChampionshipMapper championshipMapper;
    private final ActChampionshipEntryMapper championshipEntryMapper;
    private final WalletMutationApi walletMutationApi;
    private final TransactionTemplate transactionTemplate;

    @Scheduled(fixedDelay = 60000)
    public void tick() {
        try {
            int settled = settleExpiredChampionships();
            if (settled > 0) {
                log.info("锦标赛自动结算完成, count={}", settled);
            }
        } catch (Exception ex) {
            log.error("锦标赛自动结算巡检异常", ex);
        }
    }

    public int settleExpiredChampionships() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<ActChampionship> expiredList = championshipMapper.selectList(
                new LambdaQueryWrapper<ActChampionship>()
                        .eq(ActChampionship::getStatus, 1)
                        .le(ActChampionship::getEndTime, now)
                        .orderByAsc(ActChampionship::getId)
        );
        int settledCount = 0;
        for (ActChampionship champ : expiredList) {
            try {
                Boolean ok = transactionTemplate.execute(status -> settleSingleChampionship(champ));
                if (Boolean.TRUE.equals(ok)) {
                    settledCount++;
                }
            } catch (Exception ex) {
                log.error("锦标赛结算异常 championshipId={}", champ.getId(), ex);
            }
        }
        return settledCount;
    }

    private boolean settleSingleChampionship(ActChampionship champ) {
        int updated = championshipMapper.update(
                null,
                new LambdaUpdateWrapper<ActChampionship>()
                        .eq(ActChampionship::getId, champ.getId())
                        .eq(ActChampionship::getStatus, 1)
                        .set(ActChampionship::getStatus, 0)
        );
        if (updated != 1) {
            return false;
        }

        BigDecimal prizePool = champ.getPrizePool();
        if (prizePool == null || prizePool.compareTo(BigDecimal.ZERO) <= 0) {
            return true;
        }

        List<ActChampionshipEntry> entries = championshipEntryMapper.selectList(
                new LambdaQueryWrapper<ActChampionshipEntry>()
                        .eq(ActChampionshipEntry::getChampionshipId, champ.getId())
                        .gt(ActChampionshipEntry::getBetAmount, BigDecimal.ZERO)
                        .orderByDesc(ActChampionshipEntry::getBetAmount)
                        .orderByAsc(ActChampionshipEntry::getId)
        );
        if (entries.isEmpty()) {
            return true;
        }

        int winnerCount = Math.min(entries.size(), 3);
        BigDecimal[] ratios = switch (winnerCount) {
            case 1 -> RATIO_TOP1;
            case 2 -> RATIO_TOP2;
            default -> RATIO_TOP3;
        };

        for (int i = 0; i < winnerCount; i++) {
            ActChampionshipEntry entry = entries.get(i);
            BigDecimal prize = prizePool.multiply(ratios[i]).setScale(2, RoundingMode.DOWN);
            if (prize.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            int rank = i + 1;
            String bizNo = "CHAMP_" + champ.getId() + "_R" + rank;
            walletMutationApi.creditBonus(
                    entry.getUserId(),
                    "CHAMPIONSHIP_PRIZE",
                    bizNo,
                    prize,
                    BigDecimal.ONE,
                    "锦标赛第" + rank + "名奖金:" + champ.getTitle()
            );
        }
        return true;
    }
}
