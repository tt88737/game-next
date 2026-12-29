package com.gamenext.finance.service;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.entity.FinanceWalletLedger;
import com.gamenext.finance.mapper.FinanceWalletLedgerMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 钱包账变记录助手，必须在调用方 @Transactional 事务内执行。
 */
@Component
@RequiredArgsConstructor
public class FinanceLedgerHelper {

    private final FinanceWalletMapper walletMapper;
    private final FinanceWalletLedgerMapper ledgerMapper;

    /**
     * 在钱包 balance 已完成原子更新后，读取最新行记录账变（利用当前事务行锁保证前后余额严格连续）。
     */
    public void appendLedgerAfterBalanceUpdate(Long userId,
                                               String bizType,
                                               String bizOrderNo,
                                               BigDecimal delta,
                                               String remark,
                                               LocalDateTime now) {
        FinanceWallet wallet = walletMapper.selectById(userId);
        if (wallet == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        BigDecimal balanceAfter = wallet.getBalance();
        BigDecimal balanceBefore = balanceAfter.subtract(delta);

        FinanceWalletLedger ledger = new FinanceWalletLedger();
        ledger.setLedgerNo(FinanceNoGenerator.nextNo("LDG"));
        ledger.setUserId(userId);
        ledger.setBizType(bizType);
        ledger.setBizOrderNo(bizOrderNo);
        ledger.setDelta(delta);
        ledger.setBalanceBefore(balanceBefore);
        ledger.setBalanceAfter(balanceAfter);
        ledger.setRemark(remark);
        ledger.setCreateTime(now);
        ledgerMapper.insert(ledger);
    }
}
