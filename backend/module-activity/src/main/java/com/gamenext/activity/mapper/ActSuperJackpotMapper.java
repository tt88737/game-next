package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActSuperJackpot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface ActSuperJackpotMapper extends BaseMapper<ActSuperJackpot> {

    @Update("""
            UPDATE act_super_jackpot
            SET status = 'CLAIMED',
                claimed_at = #{claimedAt}
            WHERE id = #{id}
              AND user_id = #{userId}
              AND status = 'CLAIMABLE'
            """)
    int claimIfClaimable(@Param("id") Long id,
                         @Param("userId") Long userId,
                         @Param("claimedAt") LocalDateTime claimedAt);
}
