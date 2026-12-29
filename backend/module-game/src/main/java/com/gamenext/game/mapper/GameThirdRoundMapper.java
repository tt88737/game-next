package com.gamenext.game.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.game.entity.GameThirdRound;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface GameThirdRoundMapper extends BaseMapper<GameThirdRound> {

    @Select("""
            SELECT COALESCE(SUM(bet_amount), 0)
            FROM game_third_round
            WHERE user_id = #{userId} AND status = 1
            """)
    BigDecimal sumSettledBetByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT COALESCE(SUM(bet_amount), 0)
            FROM game_third_round
            WHERE user_id = #{userId}
              AND status = 1
              AND create_time >= #{startTime}
              AND create_time < #{endTime}
            """)
    BigDecimal sumSettledBetBetween(@Param("userId") Long userId,
                                    @Param("startTime") LocalDateTime startTime,
                                    @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT COALESCE(SUM(win_amount), 0)
            FROM game_third_round
            WHERE user_id = #{userId}
              AND status = 1
              AND create_time >= #{startTime}
              AND create_time < #{endTime}
            """)
    BigDecimal sumSettledWinBetween(@Param("userId") Long userId,
                                    @Param("startTime") LocalDateTime startTime,
                                    @Param("endTime") LocalDateTime endTime);

    @Select("""
            <script>
            SELECT user_id AS userId, COALESCE(SUM(bet_amount), 0) AS totalAmount
            FROM game_third_round
            WHERE status = 1
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> batchSumSettledBet(@Param("userIds") java.util.Collection<Long> userIds);

    @Select("""
            <script>
            SELECT COALESCE(SUM(bet_amount), 0)
            FROM game_third_round
            WHERE status = 1
              AND create_time &gt;= #{startTime}
              AND create_time &lt; #{endTime}
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            </script>
            """)
    BigDecimal sumSettledBetByUsersBetween(@Param("userIds") java.util.Collection<Long> userIds,
                                           @Param("startTime") LocalDateTime startTime,
                                           @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT id AS betId,
                   user_id AS userId,
                   game_code AS gameCode,
                   bet_amount AS betAmount,
                   win_amount AS payoutAmount,
                   create_time AS createdAt
            FROM game_third_round
            WHERE win_amount >= #{minAmount}
            ORDER BY win_amount DESC, id DESC
            LIMIT #{limit}
            """)
    java.util.List<com.gamenext.common.api.LargePayoutDTO> selectLargePayouts(@Param("minAmount") BigDecimal minAmount,
                                                                               @Param("limit") int limit);

    @Select("""
            SELECT user_id AS userId, COUNT(*) AS totalAmount
            FROM game_third_round
            WHERE create_time >= #{since}
            GROUP BY user_id
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> countRecentBets(@Param("since") LocalDateTime since);

    @Select("""
            SELECT user_id AS userId, COALESCE(SUM(bet_amount), 0) AS totalAmount
            FROM game_third_round
            WHERE status = 1
              AND create_time >= #{startTime}
              AND create_time < #{endTime}
            GROUP BY user_id
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> sumSettledBetGroupByUserBetween(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);
}
