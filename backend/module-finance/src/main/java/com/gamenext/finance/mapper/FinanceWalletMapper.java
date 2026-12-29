package com.gamenext.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.finance.entity.FinanceWallet;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface FinanceWalletMapper extends BaseMapper<FinanceWallet> {

    @Update("""
            UPDATE finance_wallet
            SET balance = balance + #{amount}, update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addBalance(@Param("userId") Long userId,
                   @Param("amount") BigDecimal amount,
                   @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET balance = balance + #{amount},
                required_turnover = required_turnover + #{addedTurnover},
                update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addBonusAndTurnover(@Param("userId") Long userId,
                            @Param("amount") BigDecimal amount,
                            @Param("addedTurnover") BigDecimal addedTurnover,
                            @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET balance = balance - #{amount}, update_time = #{now}
            WHERE user_id = #{userId} AND balance >= #{amount}
            """)
    int deductBalanceIfSufficient(@Param("userId") Long userId,
                                  @Param("amount") BigDecimal amount,
                                  @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET balance = balance - #{betAmount},
                required_turnover = GREATEST(required_turnover - #{realBetAmount}, 0),
                update_time = #{now}
            WHERE user_id = #{userId} AND balance >= #{betAmount}
            """)
    int deductForBet(@Param("userId") Long userId,
                     @Param("betAmount") BigDecimal betAmount,
                     @Param("realBetAmount") BigDecimal realBetAmount,
                     @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET balance = balance - #{amount},
                frozen_balance = frozen_balance + #{amount},
                update_time = #{now}
            WHERE user_id = #{userId} AND balance >= #{amount}
            """)
    int freezeForWithdraw(@Param("userId") Long userId,
                          @Param("amount") BigDecimal amount,
                          @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET frozen_balance = frozen_balance - #{amount},
                update_time = #{now}
            WHERE user_id = #{userId} AND frozen_balance >= #{amount}
            """)
    int confirmFrozenWithdraw(@Param("userId") Long userId,
                              @Param("amount") BigDecimal amount,
                              @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET balance = balance + #{amount},
                frozen_balance = frozen_balance - #{amount},
                update_time = #{now}
            WHERE user_id = #{userId} AND frozen_balance >= #{amount}
            """)
    int unfreezeForWithdrawReject(@Param("userId") Long userId,
                                    @Param("amount") BigDecimal amount,
                                    @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET required_turnover = #{amount}, update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int setRequiredTurnover(@Param("userId") Long userId,
                            @Param("amount") BigDecimal amount,
                            @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_wallet
            SET required_turnover = GREATEST(required_turnover + #{delta}, 0), update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addRequiredTurnover(@Param("userId") Long userId,
                            @Param("delta") BigDecimal delta,
                            @Param("now") LocalDateTime now);

    @Select("SELECT COALESCE(SUM(delta), 0) FROM finance_wallet_ledger WHERE user_id = #{userId}")
    BigDecimal sumLedgerDeltaByUserId(@Param("userId") Long userId);
}
