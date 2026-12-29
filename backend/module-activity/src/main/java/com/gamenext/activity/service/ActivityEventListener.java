package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.entity.ActEventConsumeLog;
import com.gamenext.activity.entity.ActPiggyBank;
import com.gamenext.activity.entity.ActSuperJackpot;
import com.gamenext.activity.entity.ActSuperJackpotRule;
import com.gamenext.activity.entity.MallScoreAccount;
import com.gamenext.activity.entity.MallScoreLedger;
import com.gamenext.activity.mapper.ActChampionshipEntryMapper;
import com.gamenext.activity.mapper.ActEventConsumeLogMapper;
import com.gamenext.activity.mapper.ActPiggyBankMapper;
import com.gamenext.activity.mapper.ActSuperJackpotMapper;
import com.gamenext.activity.mapper.ActSuperJackpotRuleMapper;
import com.gamenext.activity.mapper.MallScoreAccountMapper;
import com.gamenext.activity.mapper.MallScoreLedgerMapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.GameWinSettledEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ActivityEventListener {

    private static final String CONSUMER_BET_SETTLED = "ACTIVITY_BET_SETTLED";
    private static final BigDecimal DEFAULT_PIGGY_BANK_RATE = new BigDecimal("0.005");

    private final ActEventConsumeLogMapper consumeLogMapper;
    private final MallScoreAccountMapper scoreAccountMapper;
    private final MallScoreLedgerMapper scoreLedgerMapper;
    private final ActChampionshipEntryMapper championshipEntryMapper;
    private final ActPiggyBankMapper piggyBankMapper;
    private final ActSuperJackpotRuleMapper superJackpotRuleMapper;
    private final ActSuperJackpotMapper superJackpotMapper;
    private final SysConfigQueryApi sysConfigQueryApi;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onBetSettled(BetSettledEvent event) {
        if (event == null || event.validBetAmount() == null || event.validBetAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        if (!tryAcquireConsumeLock(CONSUMER_BET_SETTLED, event.orderNo())) {
            log.info("活动域忽略重复注单结算事件: orderNo={}", event.orderNo());
            return;
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // 1. 积分商城：1元=1分（向下取整）
        long points = event.validBetAmount().longValue();
        if (points > 0) {
            ensureScoreAccountExists(event.userId(), now);
            scoreAccountMapper.addScore(event.userId(), points, points, now);
            MallScoreAccount latest = scoreAccountMapper.selectById(event.userId());

            MallScoreLedger ledger = new MallScoreLedger();
            ledger.setUserId(event.userId());
            ledger.setBizType("BET_EARN");
            ledger.setBizNo(event.orderNo());
            ledger.setDelta(points);
            ledger.setScoreAfter(latest != null ? latest.getScore() : points);
            ledger.setRemark("有效投注获赠积分");
            ledger.setCreateTime(now);
            scoreLedgerMapper.insert(ledger);
        }

        // 2. 锦标赛：原子累加进行中已报名锦标赛的累计投注
        championshipEntryMapper.addBetAmountForActiveChampionships(event.userId(), event.validBetAmount(), now);

        // 3. 存钱罐：按配置比例自动蓄水
        BigDecimal piggyRate = sysConfigQueryApi.getDecimal("piggy_bank_rate", DEFAULT_PIGGY_BANK_RATE);
        if (piggyRate != null && piggyRate.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal piggyDelta = event.validBetAmount().multiply(piggyRate).setScale(4, RoundingMode.DOWN);
            if (piggyDelta.compareTo(BigDecimal.ZERO) > 0) {
                ensurePiggyBankExists(event.userId(), now);
                piggyBankMapper.addSavedAmount(event.userId(), piggyDelta, now);
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onGameWinSettled(GameWinSettledEvent event) {
        if (event == null || !StringUtils.hasText(event.orderNo()) || event.userId() == null
                || event.betAmount() == null || event.betAmount().compareTo(BigDecimal.ZERO) <= 0
                || event.winAmount() == null || event.winAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        String gameCode = StringUtils.hasText(event.gameCode()) ? event.gameCode().trim().toUpperCase() : "ALL";
        BigDecimal winMultiplier = event.winAmount().divide(event.betAmount(), 4, RoundingMode.DOWN);

        List<ActSuperJackpotRule> rules = superJackpotRuleMapper.selectList(
                new LambdaQueryWrapper<ActSuperJackpotRule>()
                        .eq(ActSuperJackpotRule::getStatus, 1)
                        .and(w -> w.eq(ActSuperJackpotRule::getGameCode, "ALL")
                                .or()
                                .eq(ActSuperJackpotRule::getGameCode, gameCode))
        );
        if (rules.isEmpty()) {
            return;
        }

        ActSuperJackpotRule bestRule = rules.stream()
                .filter(r -> r.getMinBetAmount() != null && event.betAmount().compareTo(r.getMinBetAmount()) >= 0)
                .filter(r -> r.getMinMultiplier() != null && winMultiplier.compareTo(r.getMinMultiplier()) >= 0)
                .filter(r -> r.getBonusAmount() != null && r.getBonusAmount().compareTo(BigDecimal.ZERO) > 0)
                .max(Comparator.comparing(ActSuperJackpotRule::getBonusAmount))
                .orElse(null);
        if (bestRule == null) {
            return;
        }

        ActSuperJackpot jackpot = new ActSuperJackpot();
        jackpot.setUserId(event.userId());
        jackpot.setGameCode(gameCode);
        jackpot.setBetAmount(event.betAmount().setScale(4, RoundingMode.HALF_UP));
        jackpot.setWinMultiplier(winMultiplier);
        jackpot.setBonusAmount(bestRule.getBonusAmount().setScale(4, RoundingMode.HALF_UP));
        jackpot.setStatus("CLAIMABLE");
        jackpot.setSourceOrderNo(event.orderNo().trim());
        jackpot.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        try {
            superJackpotMapper.insert(jackpot);
        } catch (DuplicateKeyException ignored) {
            log.info("超级大奖已存在相同来源注单，幂等忽略: orderNo={}", event.orderNo());
        }
    }

    private boolean tryAcquireConsumeLock(String consumer, String eventKey) {
        ActEventConsumeLog logEntry = new ActEventConsumeLog();
        logEntry.setConsumer(consumer);
        logEntry.setEventKey(eventKey);
        logEntry.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            consumeLogMapper.insert(logEntry);
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    private void ensureScoreAccountExists(Long userId, LocalDateTime now) {
        if (scoreAccountMapper.selectById(userId) != null) {
            return;
        }
        MallScoreAccount account = new MallScoreAccount();
        account.setUserId(userId);
        account.setScore(0L);
        account.setTotalEarned(0L);
        account.setUpdateTime(now);
        try {
            scoreAccountMapper.insert(account);
        } catch (DuplicateKeyException ignored) {
            // 并发初始化忽略
        }
    }

    private void ensurePiggyBankExists(Long userId, LocalDateTime now) {
        if (piggyBankMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ActPiggyBank>()
                        .eq(ActPiggyBank::getUserId, userId)) != null) {
            return;
        }
        ActPiggyBank piggy = new ActPiggyBank();
        piggy.setUserId(userId);
        piggy.setSavedAmount(BigDecimal.ZERO);
        piggy.setTotalClaimed(BigDecimal.ZERO);
        piggy.setUpdatedAt(now);
        try {
            piggyBankMapper.insert(piggy);
        } catch (DuplicateKeyException ignored) {
            // 并发初始化忽略
        }
    }
}
