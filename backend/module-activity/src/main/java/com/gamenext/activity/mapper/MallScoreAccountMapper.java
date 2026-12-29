package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.MallScoreAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface MallScoreAccountMapper extends BaseMapper<MallScoreAccount> {

    @Update("""
            UPDATE mall_score_account
            SET score = score + #{delta},
                total_earned = total_earned + #{earnedDelta},
                update_time = #{now}
            WHERE user_id = #{userId}
            """)
    int addScore(@Param("userId") Long userId,
                 @Param("delta") long delta,
                 @Param("earnedDelta") long earnedDelta,
                 @Param("now") LocalDateTime now);

    @Update("""
            UPDATE mall_score_account
            SET score = score - #{cost},
                update_time = #{now}
            WHERE user_id = #{userId} AND score >= #{cost}
            """)
    int deductScoreIfSufficient(@Param("userId") Long userId,
                                @Param("cost") long cost,
                                @Param("now") LocalDateTime now);
}
