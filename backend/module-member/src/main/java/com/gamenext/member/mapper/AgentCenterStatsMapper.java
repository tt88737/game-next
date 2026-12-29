package com.gamenext.member.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface AgentCenterStatsMapper {

    @Data
    class UserAmountRow {
        private Long userId;
        private BigDecimal totalAmount;
    }

    @Data
    class BetWinRow {
        private BigDecimal validBet;
        private BigDecimal winAmount;
    }

    @Data
    class UserBetWinRow {
        private Long userId;
        private BigDecimal validBet;
        private BigDecimal winAmount;
    }

    @Select("SELECT DISTINCT ancestor_id FROM member_agent_relation WHERE distance = 1 ORDER BY ancestor_id ASC")
    List<Long> listDirectAgentIds();

    @Select("""
            SELECT COALESCE(SUM(lb.real_bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(lb.win_amount), 0) AS win_amount
            FROM game_lottery_bet lb
            INNER JOIN member_agent_relation r ON r.user_id = lb.user_id AND r.distance = 1
            INNER JOIN member_user u ON u.id = lb.user_id AND u.is_test = 0
            WHERE r.ancestor_id = #{agentUserId}
              AND lb.status IN (1, 2)
              AND lb.create_time >= #{startTime}
              AND lb.create_time < #{endTime}
            """)
    BetWinRow sumDirectTeamLotteryBetween(@Param("agentUserId") Long agentUserId,
                                          @Param("startTime") LocalDateTime startTime,
                                          @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT COALESCE(SUM(tr.bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(tr.win_amount), 0) AS win_amount
            FROM game_third_round tr
            INNER JOIN member_agent_relation r ON r.user_id = tr.user_id AND r.distance = 1
            INNER JOIN member_user u ON u.id = tr.user_id AND u.is_test = 0
            WHERE r.ancestor_id = #{agentUserId}
              AND tr.status = 1
              AND tr.create_time >= #{startTime}
              AND tr.create_time < #{endTime}
            """)
    BetWinRow sumDirectTeamThirdBetween(@Param("agentUserId") Long agentUserId,
                                        @Param("startTime") LocalDateTime startTime,
                                        @Param("endTime") LocalDateTime endTime);

    @Select("""
            <script>
            SELECT user_id, COALESCE(SUM(amount), 0) AS total_amount
            FROM finance_withdraw_order
            WHERE status = 1
              AND user_id IN
              <foreach collection="userIds" item="id" open="(" separator="," close=")">
                  #{id}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    List<UserAmountRow> batchSumApprovedWithdraw(@Param("userIds") Collection<Long> userIds);

    @Select("""
            <script>
            SELECT user_id, COALESCE(SUM(amount), 0) AS total_amount
            FROM finance_recharge_order
            WHERE status = 1
              AND user_id IN
              <foreach collection="userIds" item="id" open="(" separator="," close=")">
                  #{id}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    List<UserAmountRow> batchSumApprovedRecharge(@Param("userIds") Collection<Long> userIds);

    @Select("""
            <script>
            SELECT user_id,
                   COALESCE(SUM(real_bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(win_amount), 0) AS win_amount
            FROM game_lottery_bet
            WHERE status IN (1, 2)
              AND user_id IN
              <foreach collection="userIds" item="id" open="(" separator="," close=")">
                  #{id}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    List<UserBetWinRow> batchSumUserLottery(@Param("userIds") Collection<Long> userIds);

    @Select("""
            <script>
            SELECT user_id,
                   COALESCE(SUM(bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(win_amount), 0) AS win_amount
            FROM game_third_round
            WHERE status = 1
              AND user_id IN
              <foreach collection="userIds" item="id" open="(" separator="," close=")">
                  #{id}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    List<UserBetWinRow> batchSumUserThird(@Param("userIds") Collection<Long> userIds);

    @Select("SELECT COALESCE(SUM(rebate_amount), 0) FROM member_rebate_record WHERE beneficiary_id = #{agentUserId}")
    BigDecimal sumTurnoverRebateByAgent(@Param("agentUserId") Long agentUserId);

    @Select("SELECT COALESCE(SUM(rebate_amount), 0) FROM member_profit_rebate_record WHERE agent_user_id = #{agentUserId} AND status = 'SETTLED'")
    BigDecimal sumProfitRebateByAgent(@Param("agentUserId") Long agentUserId);
}
