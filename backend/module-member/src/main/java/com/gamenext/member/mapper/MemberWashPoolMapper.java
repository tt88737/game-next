package com.gamenext.member.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.member.entity.MemberWashPool;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface MemberWashPoolMapper extends BaseMapper<MemberWashPool> {

    @Update("""
            UPDATE member_wash_pool
            SET pending_bet_amount = pending_bet_amount + #{betAmount},
                update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addPendingBet(@Param("userId") Long userId,
                      @Param("betAmount") BigDecimal betAmount,
                      @Param("now") LocalDateTime now);

    @Update("""
            UPDATE member_wash_pool
            SET pending_bet_amount = 0,
                total_washed_amount = total_washed_amount + #{washAmount},
                update_time = #{now}
            WHERE user_id = #{userId}
              AND pending_bet_amount = #{expectedPendingBet}
              AND pending_bet_amount >= #{minRequiredBet}
            """)
    int claimWash(@Param("userId") Long userId,
                  @Param("expectedPendingBet") BigDecimal expectedPendingBet,
                  @Param("minRequiredBet") BigDecimal minRequiredBet,
                  @Param("washAmount") BigDecimal washAmount,
                  @Param("now") LocalDateTime now);
}
