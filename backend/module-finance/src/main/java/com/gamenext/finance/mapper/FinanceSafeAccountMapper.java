package com.gamenext.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.finance.entity.FinanceSafeAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface FinanceSafeAccountMapper extends BaseMapper<FinanceSafeAccount> {

    @Select("SELECT * FROM finance_safe_account WHERE user_id = #{userId} FOR UPDATE")
    FinanceSafeAccount selectByIdForUpdate(@Param("userId") Long userId);

    @Update("""
            UPDATE finance_safe_account
            SET balance = balance + #{amount}, update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addBalance(@Param("userId") Long userId,
                   @Param("amount") BigDecimal amount,
                   @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_safe_account
            SET balance = balance - #{amount}, update_time = #{now}
            WHERE user_id = #{userId} AND balance >= #{amount}
            """)
    int deductBalanceIfSufficient(@Param("userId") Long userId,
                                  @Param("amount") BigDecimal amount,
                                  @Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_safe_account
            SET total_interest = total_interest + #{interest}, update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addTotalInterest(@Param("userId") Long userId,
                         @Param("interest") BigDecimal interest,
                         @Param("now") LocalDateTime now);
}
