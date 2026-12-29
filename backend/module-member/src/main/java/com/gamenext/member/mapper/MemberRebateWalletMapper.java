package com.gamenext.member.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.member.entity.MemberRebateWallet;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface MemberRebateWalletMapper extends BaseMapper<MemberRebateWallet> {

    @Update("""
            UPDATE member_rebate_wallet
            SET pending_amount = pending_amount + #{amount},
                update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addPendingAmount(@Param("userId") Long userId,
                         @Param("amount") BigDecimal amount,
                         @Param("now") LocalDateTime now);

    @Update("""
            UPDATE member_rebate_wallet
            SET pending_amount = 0,
                total_claimed_amount = total_claimed_amount + #{claimAmount},
                update_time = #{now}
            WHERE user_id = #{userId}
              AND pending_amount = #{claimAmount}
              AND pending_amount > 0
            """)
    int claimAllPending(@Param("userId") Long userId,
                        @Param("claimAmount") BigDecimal claimAmount,
                        @Param("now") LocalDateTime now);
}
