package com.gamenext.game.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.game.entity.GameLotteryBet;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface GameLotteryBetMapper extends BaseMapper<GameLotteryBet> {

    @Update("""
            UPDATE game_lottery_bet
            SET status = #{status},
                odds = #{odds},
                win_amount = #{winAmount},
                settle_time = #{settleTime}
            WHERE id = #{id} AND status = 0
            """)
    int settleIfPending(@Param("id") Long id,
                        @Param("status") Integer status,
                        @Param("odds") BigDecimal odds,
                        @Param("winAmount") BigDecimal winAmount,
                        @Param("settleTime") LocalDateTime settleTime);

    @Select("""
            SELECT COALESCE(SUM(real_bet_amount), 0)
            FROM game_lottery_bet
            WHERE user_id = #{userId} AND status IN (1, 2)
            """)
    BigDecimal sumSettledRealBetByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT COALESCE(SUM(real_bet_amount), 0)
            FROM game_lottery_bet
            WHERE user_id = #{userId}
              AND status IN (1, 2)
              AND COALESCE(settle_time, create_time) >= #{startTime}
              AND COALESCE(settle_time, create_time) < #{endTime}
            """)
    BigDecimal sumSettledRealBetBetween(@Param("userId") Long userId,
                                        @Param("startTime") LocalDateTime startTime,
                                        @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT COALESCE(SUM(win_amount), 0)
            FROM game_lottery_bet
            WHERE user_id = #{userId}
              AND status IN (1, 2)
              AND COALESCE(settle_time, create_time) >= #{startTime}
              AND COALESCE(settle_time, create_time) < #{endTime}
            """)
    BigDecimal sumSettledWinBetween(@Param("userId") Long userId,
                                    @Param("startTime") LocalDateTime startTime,
                                    @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT bet_amount
            FROM game_lottery_bet
            WHERE user_id = #{userId}
              AND room_code = #{roomCode}
              AND issue_no = #{issueNo}
              AND play_code = #{playCode}
            FOR UPDATE
            """)
    java.util.List<BigDecimal> selectPeriodBetAmountsForUpdate(@Param("userId") Long userId,
                                                                @Param("roomCode") String roomCode,
                                                                @Param("issueNo") String issueNo,
                                                                @Param("playCode") String playCode);

    @Select("""
            <script>
            SELECT user_id AS userId, COALESCE(SUM(real_bet_amount), 0) AS totalAmount
            FROM game_lottery_bet
            WHERE status IN (1, 2)
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> batchSumSettledRealBet(@Param("userIds") java.util.Collection<Long> userIds);

    @Select("""
            <script>
            SELECT COALESCE(SUM(real_bet_amount), 0)
            FROM game_lottery_bet
            WHERE status IN (1, 2)
              AND COALESCE(settle_time, create_time) &gt;= #{startTime}
              AND COALESCE(settle_time, create_time) &lt; #{endTime}
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            </script>
            """)
    BigDecimal sumSettledRealBetByUsersBetween(@Param("userIds") java.util.Collection<Long> userIds,
                                               @Param("startTime") LocalDateTime startTime,
                                               @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT id AS betId,
                   user_id AS userId,
                   game_kind AS gameCode,
                   bet_amount AS betAmount,
                   win_amount AS payoutAmount,
                   create_time AS createdAt
            FROM game_lottery_bet
            WHERE win_amount >= #{minAmount}
            ORDER BY win_amount DESC, id DESC
            LIMIT #{limit}
            """)
    java.util.List<com.gamenext.common.api.LargePayoutDTO> selectLargePayouts(@Param("minAmount") BigDecimal minAmount,
                                                                               @Param("limit") int limit);

    @Select("""
            SELECT user_id AS userId, COUNT(*) AS totalAmount
            FROM game_lottery_bet
            WHERE create_time >= #{since}
            GROUP BY user_id
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> countRecentBets(@Param("since") LocalDateTime since);

    @Select("""
            SELECT user_id AS userId, COALESCE(SUM(real_bet_amount), 0) AS totalAmount
            FROM game_lottery_bet
            WHERE status IN (1, 2)
              AND COALESCE(settle_time, create_time) >= #{startTime}
              AND COALESCE(settle_time, create_time) < #{endTime}
            GROUP BY user_id
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> sumSettledRealBetGroupByUserBetween(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);
}
