package com.gamenext.member.service;

import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.RechargeApprovedEvent;
import com.gamenext.member.entity.MemberEventConsumeLog;
import com.gamenext.member.mapper.MemberEventConsumeLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Component
@RequiredArgsConstructor
public class MemberGrowthEventListener {

    private static final String CONSUMER_BET_SETTLED = "GROWTH_BET_SETTLED";
    private static final String CONSUMER_RECHARGE_APPROVED = "GROWTH_RECHARGE_APPROVED";

    private final MemberEventConsumeLogMapper consumeLogMapper;
    private final MemberGrowthService growthService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onBetSettled(BetSettledEvent event) {
        if (!tryAcquireConsumeLock(CONSUMER_BET_SETTLED, event.orderNo())) {
            log.info("忽略重复注单结算事件: orderNo={}", event.orderNo());
            return;
        }
        growthService.handleBetSettled(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onRechargeApproved(RechargeApprovedEvent event) {
        if (!tryAcquireConsumeLock(CONSUMER_RECHARGE_APPROVED, event.orderNo())) {
            log.info("忽略重复充值审核事件: orderNo={}", event.orderNo());
            return;
        }
        growthService.handleRechargeApproved(event);
    }

    private boolean tryAcquireConsumeLock(String consumer, String eventKey) {
        MemberEventConsumeLog logEntry = new MemberEventConsumeLog();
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
}
