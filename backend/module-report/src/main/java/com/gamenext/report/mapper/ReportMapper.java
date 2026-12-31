package com.gamenext.report.mapper;

import com.gamenext.report.dto.AgentReportVO;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ReportMapper {

    @Data
    class BetSummaryRow {
        private BigDecimal validBet;
        private BigDecimal winAmount;
    }

    @Data
    class DailyCountRow {
        private LocalDate statDate;
        private long cnt;
    }

    @Data
    class DailyAmountRow {
        private LocalDate statDate;
        private BigDecimal amount;
    }

    @Data
    class DailyBetRow {
        private LocalDate statDate;
        private BigDecimal validBet;
        private BigDecimal winAmount;
    }

    @Data
    class DepositTiersRow {
        private long firstDepositUsers;
        private BigDecimal firstDepositAmount;
        private long secondDepositUsers;
        private BigDecimal secondDepositAmount;
        private long thirdPlusDepositUsers;
        private BigDecimal thirdPlusDepositAmount;
    }

    @Data
    class SafeDailyRow {
        private LocalDate statDate;
        private BigDecimal depositAmount;
        private BigDecimal withdrawAmount;
        private BigDecimal interestPaid;
    }

    @Data
    class GameStatsRow {
        private String gameCode;
        private String gameName;
        private long betCount;
        private long playerCount;
        private BigDecimal validBet;
        private BigDecimal winAmount;
    }

    @Data
    class CohortRegRow {
        private LocalDate regDate;
        private long regCount;
    }

    @Data
    class CohortLoginRow {
        private LocalDate regDate;
        private LocalDate loginDate;
        private long activeCount;
    }

    @Data
    class FirstWithdrawDailyRow {
        private LocalDate statDate;
        private long firstWithdrawUsers;
        private BigDecimal firstWithdrawAmount;
        private long totalWithdrawUsers;
        private BigDecimal totalWithdrawAmount;
    }

    @Data
    class WithdrawStatsDailyRow {
        private LocalDate statDate;
        private long totalCount;
        private long approvedCount;
        private long rejectedCount;
        private long pendingCount;
        private BigDecimal withdrawAmount;
        private BigDecimal appliedAmount;
    }

    @Data
    class RewardDailyRow {
        private LocalDate statDate;
        private BigDecimal activityAmount;
        private BigDecimal vipAmount;
        private BigDecimal washAmount;
        private BigDecimal rebateAmount;
        private BigDecimal discountAmount;
    }

    @Data
    class SafeDailyDetailRow {
        private LocalDate statDate;
        private BigDecimal depositAmount;
        private BigDecimal withdrawAmount;
        private BigDecimal interestPaid;
        private long depositCount;
        private long withdrawCount;
        private long interestUsers;
    }

    @Data
    class LtvLifecycleRow {
        private LocalDate regDate;
        private String channelCode;
        private long registerCount;
        private long payingUsers;
        private BigDecimal totalRecharge;
        private BigDecimal totalWithdraw;
    }

    @Data
    class ChannelMetaRow {
        private String channelCode;
        private String channelName;
        private BigDecimal adCost;
    }

    @Data
    class TrialRoiChannelRow {
        private String channelCode;
        private long registerCount;
        private long firstDepositUsers;
        private BigDecimal totalRecharge;
        private BigDecimal totalWithdraw;
        private long trialUsers;
    }

    @Data
    class LoginActiveDailyRow {
        private LocalDate statDate;
        private long dau;
        private long loginCount;
        private long failCount;
    }

    @Data
    class MemberPhoneRow {
        private Long id;
        private String account;
        private String phone;
    }

    @Select("""
            <script>
            SELECT COUNT(*) FROM member_user
            <where>
                <if test="startTime != null"> AND create_time &gt;= #{startTime}</if>
                <if test="endTime != null"> AND create_time &lt; #{endTime}</if>
                <if test="excludeTest"> AND is_test = 0</if>
            </where>
            </script>
            """)
    long countRegister(@Param("startTime") LocalDateTime startTime,
                       @Param("endTime") LocalDateTime endTime,
                       @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT COALESCE(SUM(amount), 0) FROM finance_recharge_order r
            WHERE r.status = 1
            <if test="startTime != null"> AND r.create_time &gt;= #{startTime}</if>
            <if test="endTime != null"> AND r.create_time &lt; #{endTime}</if>
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = r.user_id AND u.is_test = 0)</if>
            </script>
            """)
    BigDecimal sumRecharge(@Param("startTime") LocalDateTime startTime,
                           @Param("endTime") LocalDateTime endTime,
                           @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT COALESCE(SUM(amount), 0) FROM finance_withdraw_order w
            WHERE w.status = 1
            <if test="startTime != null"> AND w.create_time &gt;= #{startTime}</if>
            <if test="endTime != null"> AND w.create_time &lt; #{endTime}</if>
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = w.user_id AND u.is_test = 0)</if>
            </script>
            """)
    BigDecimal sumWithdraw(@Param("startTime") LocalDateTime startTime,
                           @Param("endTime") LocalDateTime endTime,
                           @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT COALESCE(SUM(b.real_bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(b.win_amount), 0) AS win_amount
            FROM game_lottery_bet b
            WHERE b.status IN (1, 2)
            <if test="startTime != null"> AND b.create_time &gt;= #{startTime}</if>
            <if test="endTime != null"> AND b.create_time &lt; #{endTime}</if>
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = b.user_id AND u.is_test = 0)</if>
            </script>
            """)
    BetSummaryRow sumLotteryStats(@Param("startTime") LocalDateTime startTime,
                                  @Param("endTime") LocalDateTime endTime,
                                  @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT COALESCE(SUM(t.bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(t.win_amount), 0) AS win_amount
            FROM game_third_round t
            WHERE t.status = 1
            <if test="startTime != null"> AND t.create_time &gt;= #{startTime}</if>
            <if test="endTime != null"> AND t.create_time &lt; #{endTime}</if>
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = t.user_id AND u.is_test = 0)</if>
            </script>
            """)
    BetSummaryRow sumThirdStats(@Param("startTime") LocalDateTime startTime,
                                @Param("endTime") LocalDateTime endTime,
                                @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(create_time AS DATE) AS stat_date, COUNT(*) AS cnt
            FROM member_user
            WHERE create_time &gt;= #{startTime} AND create_time &lt; #{endTime}
            <if test="excludeTest"> AND is_test = 0</if>
            GROUP BY CAST(create_time AS DATE)
            </script>
            """)
    List<DailyCountRow> dailyRegister(@Param("startTime") LocalDateTime startTime,
                                      @Param("endTime") LocalDateTime endTime,
                                      @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(r.create_time AS DATE) AS stat_date, COALESCE(SUM(r.amount), 0) AS amount
            FROM finance_recharge_order r
            WHERE r.status = 1 AND r.create_time &gt;= #{startTime} AND r.create_time &lt; #{endTime}
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = r.user_id AND u.is_test = 0)</if>
            GROUP BY CAST(r.create_time AS DATE)
            </script>
            """)
    List<DailyAmountRow> dailyRecharge(@Param("startTime") LocalDateTime startTime,
                                       @Param("endTime") LocalDateTime endTime,
                                       @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(w.create_time AS DATE) AS stat_date, COALESCE(SUM(w.amount), 0) AS amount
            FROM finance_withdraw_order w
            WHERE w.status = 1 AND w.create_time &gt;= #{startTime} AND w.create_time &lt; #{endTime}
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = w.user_id AND u.is_test = 0)</if>
            GROUP BY CAST(w.create_time AS DATE)
            </script>
            """)
    List<DailyAmountRow> dailyWithdraw(@Param("startTime") LocalDateTime startTime,
                                       @Param("endTime") LocalDateTime endTime,
                                       @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(b.create_time AS DATE) AS stat_date,
                   COALESCE(SUM(b.real_bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(b.win_amount), 0) AS win_amount
            FROM game_lottery_bet b
            WHERE b.status IN (1, 2) AND b.create_time &gt;= #{startTime} AND b.create_time &lt; #{endTime}
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = b.user_id AND u.is_test = 0)</if>
            GROUP BY CAST(b.create_time AS DATE)
            </script>
            """)
    List<DailyBetRow> dailyLotteryBet(@Param("startTime") LocalDateTime startTime,
                                      @Param("endTime") LocalDateTime endTime,
                                      @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(t.create_time AS DATE) AS stat_date,
                   COALESCE(SUM(t.bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(t.win_amount), 0) AS win_amount
            FROM game_third_round t
            WHERE t.status = 1 AND t.create_time &gt;= #{startTime} AND t.create_time &lt; #{endTime}
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = t.user_id AND u.is_test = 0)</if>
            GROUP BY CAST(t.create_time AS DATE)
            </script>
            """)
    List<DailyBetRow> dailyThirdRound(@Param("startTime") LocalDateTime startTime,
                                      @Param("endTime") LocalDateTime endTime,
                                      @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT COUNT(*) FROM member_user m
            WHERE m.is_test = 0
            <if test="account != null and account != ''">
                AND m.account LIKE CONCAT('%', #{account}, '%')
            </if>
            </script>
            """)
    long countAgent(@Param("account") String account);

    @Select("""
            <script>
            SELECT m.id AS user_id,
                   m.account,
                   m.invite_code,
                   m.vip_level,
                   (SELECT COUNT(*) FROM member_agent_relation r
                    INNER JOIN member_user su ON su.id = r.user_id
                    WHERE r.ancestor_id = m.id AND su.is_test = 0) AS sub_count,
                   (COALESCE((SELECT SUM(lb.real_bet_amount) FROM game_lottery_bet lb
                              INNER JOIN member_agent_relation r1 ON r1.user_id = lb.user_id
                              INNER JOIN member_user u1 ON u1.id = lb.user_id
                              WHERE r1.ancestor_id = m.id AND u1.is_test = 0 AND lb.status IN (1, 2)), 0)
                    + COALESCE((SELECT SUM(tr.bet_amount) FROM game_third_round tr
                              INNER JOIN member_agent_relation r2 ON r2.user_id = tr.user_id
                              INNER JOIN member_user u2 ON u2.id = tr.user_id
                              WHERE r2.ancestor_id = m.id AND u2.is_test = 0 AND tr.status = 1), 0)) AS team_valid_bet,
                   COALESCE((SELECT SUM(rr.rebate_amount) FROM member_rebate_record rr WHERE rr.beneficiary_id = m.id), 0) AS total_earned_rebate
            FROM member_user m
            WHERE m.is_test = 0
            <if test="account != null and account != ''">
                AND m.account LIKE CONCAT('%', #{account}, '%')
            </if>
            ORDER BY total_earned_rebate DESC, sub_count DESC, m.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<AgentReportVO> selectAgentPage(@Param("account") String account,
                                        @Param("offset") long offset,
                                        @Param("limit") long limit);

    @Select("""
            SELECT COUNT(DISTINCT CASE WHEN seq = 1 THEN user_id END) AS first_deposit_users,
                   COALESCE(SUM(CASE WHEN seq = 1 THEN amount ELSE 0 END), 0) AS first_deposit_amount,
                   COUNT(DISTINCT CASE WHEN seq = 2 THEN user_id END) AS second_deposit_users,
                   COALESCE(SUM(CASE WHEN seq = 2 THEN amount ELSE 0 END), 0) AS second_deposit_amount,
                   COUNT(DISTINCT CASE WHEN seq >= 3 THEN user_id END) AS third_plus_deposit_users,
                   COALESCE(SUM(CASE WHEN seq >= 3 THEN amount ELSE 0 END), 0) AS third_plus_deposit_amount
            FROM (
                SELECT r.user_id,
                       r.amount,
                       ROW_NUMBER() OVER (PARTITION BY r.user_id ORDER BY r.create_time ASC, r.id ASC) AS seq
                FROM finance_recharge_order r
                WHERE r.status = 1
                  AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = r.user_id AND u.is_test = 0)
            ) t
            """)
    DepositTiersRow aggregateDepositTiers();

    @Select("""
            SELECT CAST(s.create_time AS DATE) AS stat_date,
                   COALESCE(SUM(CASE WHEN s.record_type = 'TRANSFER_IN' THEN s.amount ELSE 0 END), 0) AS deposit_amount,
                   COALESCE(SUM(CASE WHEN s.record_type = 'TRANSFER_OUT' THEN s.amount ELSE 0 END), 0) AS withdraw_amount,
                   COALESCE(SUM(CASE WHEN s.record_type = 'INTEREST' THEN s.amount ELSE 0 END), 0) AS interest_paid
            FROM finance_safe_record s
            WHERE s.create_time >= #{startTime} AND s.create_time < #{endTime}
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = s.user_id AND u.is_test = 0)
            GROUP BY CAST(s.create_time AS DATE)
            """)
    List<SafeDailyRow> dailySafeStats(@Param("startTime") LocalDateTime startTime,
                                      @Param("endTime") LocalDateTime endTime);

    @Select("SELECT COUNT(*) FROM member_user WHERE is_test = 0")
    long countTotalMembers();

    @Select("""
            SELECT COUNT(DISTINCT l.user_id)
            FROM member_login_log l
            WHERE l.login_status = 'SUCCESS'
              AND l.created_at >= #{startTime}
              AND l.created_at < #{endTime}
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = l.user_id AND u.is_test = 0)
            """)
    long countActiveMembers(@Param("startTime") LocalDateTime startTime,
                            @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT COUNT(DISTINCT r.user_id)
            FROM finance_recharge_order r
            WHERE r.status = 1
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = r.user_id AND u.is_test = 0)
            """)
    long countRechargedMembers();

    @Select("SELECT COUNT(*) FROM finance_recharge_order WHERE status = 0")
    long countPendingRecharge();

    @Select("SELECT COUNT(*) FROM finance_withdraw_order WHERE status = 0")
    long countPendingWithdraw();

    @Select("SELECT COUNT(*) FROM ops_replenishment_record WHERE status = 'PENDING'")
    long countPendingReplenish();

    @Select("SELECT COUNT(*) FROM sys_work_order WHERE status = 0")
    long countPendingWorkOrder();

    @Select("SELECT COUNT(*) FROM finance_pay_channel WHERE circuit_open_until IS NOT NULL AND circuit_open_until > #{now}")
    long countCircuitOpenChannels(@Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT b.game_kind AS game_code,
                   b.game_kind AS game_name,
                   COUNT(*) AS bet_count,
                   COUNT(DISTINCT b.user_id) AS player_count,
                   COALESCE(SUM(b.real_bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(b.win_amount), 0) AS win_amount
            FROM game_lottery_bet b
            WHERE b.status IN (1, 2)
            <if test="startTime != null"> AND b.create_time &gt;= #{startTime}</if>
            <if test="endTime != null"> AND b.create_time &lt; #{endTime}</if>
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = b.user_id AND u.is_test = 0)</if>
            GROUP BY b.game_kind
            </script>
            """)
    List<GameStatsRow> aggregateLotteryGameReport(@Param("startTime") LocalDateTime startTime,
                                                  @Param("endTime") LocalDateTime endTime,
                                                  @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT t.game_code AS game_code,
                   COALESCE(MAX(c.game_name), t.game_code) AS game_name,
                   COUNT(*) AS bet_count,
                   COUNT(DISTINCT t.user_id) AS player_count,
                   COALESCE(SUM(t.bet_amount), 0) AS valid_bet,
                   COALESCE(SUM(t.win_amount), 0) AS win_amount
            FROM game_third_round t
            LEFT JOIN game_third_catalog c ON c.game_code = t.game_code
            WHERE t.status = 1
            <if test="startTime != null"> AND t.create_time &gt;= #{startTime}</if>
            <if test="endTime != null"> AND t.create_time &lt; #{endTime}</if>
            <if test="excludeTest"> AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = t.user_id AND u.is_test = 0)</if>
            GROUP BY t.game_code
            </script>
            """)
    List<GameStatsRow> aggregateThirdGameReport(@Param("startTime") LocalDateTime startTime,
                                                @Param("endTime") LocalDateTime endTime,
                                                @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(u.create_time AS DATE) AS reg_date, COUNT(*) AS reg_count
            FROM member_user u
            WHERE u.is_test = 0
              AND u.create_time &gt;= #{startTime}
              AND u.create_time &lt; #{endTime}
            <if test="channelCode != null and channelCode != ''">
              AND u.channel_code = #{channelCode}
            </if>
            GROUP BY CAST(u.create_time AS DATE)
            </script>
            """)
    List<CohortRegRow> dailyCohortRegister(@Param("startTime") LocalDateTime startTime,
                                           @Param("endTime") LocalDateTime endTime,
                                           @Param("channelCode") String channelCode);

    @Select("""
            <script>
            SELECT CAST(u.create_time AS DATE) AS reg_date,
                   CAST(l.created_at AS DATE) AS login_date,
                   COUNT(DISTINCT l.user_id) AS active_count
            FROM member_user u
            INNER JOIN member_login_log l ON l.user_id = u.id
            WHERE u.is_test = 0
              AND l.login_status = 'SUCCESS'
              AND u.create_time &gt;= #{startTime}
              AND u.create_time &lt; #{endTime}
              AND l.created_at &gt;= #{startTime}
              AND l.created_at &lt; #{endTime}
            <if test="channelCode != null and channelCode != ''">
              AND u.channel_code = #{channelCode}
            </if>
            GROUP BY CAST(u.create_time AS DATE), CAST(l.created_at AS DATE)
            </script>
            """)
    List<CohortLoginRow> dailyCohortRetention(@Param("startTime") LocalDateTime startTime,
                                              @Param("endTime") LocalDateTime endTime,
                                              @Param("channelCode") String channelCode);

    @Select("""
            <script>
            SELECT CAST(t.create_time AS DATE) AS stat_date,
                   COUNT(DISTINCT CASE WHEN t.seq = 1 THEN t.user_id END) AS first_withdraw_users,
                   COALESCE(SUM(CASE WHEN t.seq = 1 THEN t.amount ELSE 0 END), 0) AS first_withdraw_amount,
                   COUNT(DISTINCT t.user_id) AS total_withdraw_users,
                   COALESCE(SUM(t.amount), 0) AS total_withdraw_amount
            FROM (
                SELECT w.user_id,
                       w.amount,
                       w.create_time,
                       ROW_NUMBER() OVER (PARTITION BY w.user_id ORDER BY w.create_time ASC, w.id ASC) AS seq
                FROM finance_withdraw_order w
                WHERE w.status = 1
                <if test="excludeTest">
                  AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = w.user_id AND u.is_test = 0)
                </if>
            ) t
            WHERE t.create_time &gt;= #{startTime}
              AND t.create_time &lt; #{endTime}
            GROUP BY CAST(t.create_time AS DATE)
            </script>
            """)
    List<FirstWithdrawDailyRow> dailyFirstWithdraw(@Param("startTime") LocalDateTime startTime,
                                                   @Param("endTime") LocalDateTime endTime,
                                                   @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(w.create_time AS DATE) AS stat_date,
                   COUNT(*) AS total_count,
                   COUNT(CASE WHEN w.status = 1 THEN 1 END) AS approved_count,
                   COUNT(CASE WHEN w.status = 2 THEN 1 END) AS rejected_count,
                   COUNT(CASE WHEN w.status = 0 THEN 1 END) AS pending_count,
                   COALESCE(SUM(CASE WHEN w.status = 1 THEN w.amount ELSE 0 END), 0) AS withdraw_amount,
                   COALESCE(SUM(w.amount), 0) AS applied_amount
            FROM finance_withdraw_order w
            WHERE w.create_time &gt;= #{startTime}
              AND w.create_time &lt; #{endTime}
            <if test="excludeTest">
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = w.user_id AND u.is_test = 0)
            </if>
            GROUP BY CAST(w.create_time AS DATE)
            </script>
            """)
    List<WithdrawStatsDailyRow> dailyWithdrawStats(@Param("startTime") LocalDateTime startTime,
                                                   @Param("endTime") LocalDateTime endTime,
                                                   @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(l.create_time AS DATE) AS stat_date,
                   COALESCE(SUM(CASE WHEN l.biz_type = 'VIP_REWARD' THEN l.delta ELSE 0 END), 0) AS vip_amount,
                   COALESCE(SUM(CASE WHEN l.biz_type = 'WASH_REBATE' THEN l.delta ELSE 0 END), 0) AS wash_amount,
                   COALESCE(SUM(CASE WHEN l.biz_type IN ('AGENT_REBATE', 'PROFIT_REBATE') THEN l.delta ELSE 0 END), 0) AS rebate_amount,
                   COALESCE(SUM(CASE WHEN l.biz_type IN ('MANUAL_DISCOUNT', 'DISCOUNT_GIFT', 'MANUAL_BONUS', 'COMPENSATION', 'VIP_GIFT') THEN l.delta ELSE 0 END), 0) AS discount_amount,
                   COALESCE(SUM(CASE WHEN l.biz_type NOT IN ('VIP_REWARD', 'WASH_REBATE', 'AGENT_REBATE', 'PROFIT_REBATE', 'MANUAL_DISCOUNT', 'DISCOUNT_GIFT', 'MANUAL_BONUS', 'COMPENSATION', 'VIP_GIFT') THEN l.delta ELSE 0 END), 0) AS activity_amount
            FROM finance_wallet_ledger l
            WHERE l.delta &gt; 0
              AND l.create_time &gt;= #{startTime}
              AND l.create_time &lt; #{endTime}
              AND l.biz_type NOT IN ('RECHARGE', 'MANUAL_ADD', 'WITHDRAW_REJECT_REFUND', 'GAME_WIN', 'GAME_CANCEL', 'SAFE_OUT', 'SAFE_INTEREST', 'THIRD_TRANSFER_OUT', 'THIRD_RECOVERY', 'UTR_REPLENISH')
            <if test="excludeTest">
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = l.user_id AND u.is_test = 0)
            </if>
            GROUP BY CAST(l.create_time AS DATE)
            </script>
            """)
    List<RewardDailyRow> dailyRewardOverview(@Param("startTime") LocalDateTime startTime,
                                             @Param("endTime") LocalDateTime endTime,
                                             @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(s.create_time AS DATE) AS stat_date,
                   COALESCE(SUM(CASE WHEN s.record_type = 'TRANSFER_IN' THEN s.amount ELSE 0 END), 0) AS deposit_amount,
                   COALESCE(SUM(CASE WHEN s.record_type = 'TRANSFER_OUT' THEN s.amount ELSE 0 END), 0) AS withdraw_amount,
                   COALESCE(SUM(CASE WHEN s.record_type = 'INTEREST' THEN s.amount ELSE 0 END), 0) AS interest_paid,
                   COUNT(CASE WHEN s.record_type = 'TRANSFER_IN' THEN 1 END) AS deposit_count,
                   COUNT(CASE WHEN s.record_type = 'TRANSFER_OUT' THEN 1 END) AS withdraw_count,
                   COUNT(DISTINCT CASE WHEN s.record_type = 'INTEREST' THEN s.user_id END) AS interest_users
            FROM finance_safe_record s
            WHERE s.create_time &gt;= #{startTime}
              AND s.create_time &lt; #{endTime}
            <if test="excludeTest">
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = s.user_id AND u.is_test = 0)
            </if>
            GROUP BY CAST(s.create_time AS DATE)
            </script>
            """)
    List<SafeDailyDetailRow> dailySafeDetailStats(@Param("startTime") LocalDateTime startTime,
                                                  @Param("endTime") LocalDateTime endTime,
                                                  @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(u.create_time AS DATE) AS reg_date,
                   COALESCE(NULLIF(u.channel_code, ''), 'organic') AS channel_code,
                   COUNT(*) AS register_count,
                   COUNT(CASE WHEN COALESCE(r.total_recharge, 0) &gt; 0 THEN 1 END) AS paying_users,
                   COALESCE(SUM(COALESCE(r.total_recharge, 0)), 0) AS total_recharge,
                   COALESCE(SUM(COALESCE(w.total_withdraw, 0)), 0) AS total_withdraw
            FROM member_user u
            LEFT JOIN (
                SELECT user_id, SUM(amount) AS total_recharge
                FROM finance_recharge_order
                WHERE status = 1
                GROUP BY user_id
            ) r ON r.user_id = u.id
            LEFT JOIN (
                SELECT user_id, SUM(amount) AS total_withdraw
                FROM finance_withdraw_order
                WHERE status = 1
                GROUP BY user_id
            ) w ON w.user_id = u.id
            WHERE u.create_time &gt;= #{startTime}
              AND u.create_time &lt; #{endTime}
            <if test="excludeTest"> AND u.is_test = 0</if>
            <if test="channelCode != null and channelCode != ''">
              AND COALESCE(NULLIF(u.channel_code, ''), 'organic') = #{channelCode}
            </if>
            GROUP BY CAST(u.create_time AS DATE), COALESCE(NULLIF(u.channel_code, ''), 'organic')
            ORDER BY reg_date DESC, total_recharge DESC
            </script>
            """)
    List<LtvLifecycleRow> aggregateLtvLifecycle(@Param("startTime") LocalDateTime startTime,
                                                @Param("endTime") LocalDateTime endTime,
                                                @Param("channelCode") String channelCode,
                                                @Param("excludeTest") boolean excludeTest);

    @Select("SELECT channel_code, channel_name, ad_cost FROM ops_channel ORDER BY id ASC")
    List<ChannelMetaRow> listChannelMetas();

    @Select("""
            <script>
            SELECT COALESCE(NULLIF(u.channel_code, ''), 'organic') AS channel_code,
                   COUNT(*) AS register_count,
                   COUNT(CASE WHEN COALESCE(r.total_recharge, 0) &gt; 0 THEN 1 END) AS first_deposit_users,
                   COALESCE(SUM(COALESCE(r.total_recharge, 0)), 0) AS total_recharge,
                   COALESCE(SUM(COALESCE(w.total_withdraw, 0)), 0) AS total_withdraw,
                   COUNT(CASE WHEN tr.user_id IS NOT NULL THEN 1 END) AS trial_users
            FROM member_user u
            LEFT JOIN (
                SELECT user_id, SUM(amount) AS total_recharge
                FROM finance_recharge_order
                WHERE status = 1
                GROUP BY user_id
            ) r ON r.user_id = u.id
            LEFT JOIN (
                SELECT user_id, SUM(amount) AS total_withdraw
                FROM finance_withdraw_order
                WHERE status = 1
                GROUP BY user_id
            ) w ON w.user_id = u.id
            LEFT JOIN (
                SELECT DISTINCT user_id
                FROM game_third_round
                WHERE status = 1
            ) tr ON tr.user_id = u.id
            WHERE u.create_time &gt;= #{startTime}
              AND u.create_time &lt; #{endTime}
            <if test="excludeTest"> AND u.is_test = 0</if>
            GROUP BY COALESCE(NULLIF(u.channel_code, ''), 'organic')
            </script>
            """)
    List<TrialRoiChannelRow> aggregateTrialRoiByChannel(@Param("startTime") LocalDateTime startTime,
                                                        @Param("endTime") LocalDateTime endTime,
                                                        @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT CAST(l.created_at AS DATE) AS stat_date,
                   COUNT(DISTINCT CASE WHEN l.login_status = 'SUCCESS' THEN l.user_id END) AS dau,
                   COUNT(CASE WHEN l.login_status = 'SUCCESS' THEN 1 END) AS login_count,
                   COUNT(CASE WHEN l.login_status = 'FAIL' THEN 1 END) AS fail_count
            FROM member_login_log l
            WHERE l.created_at &gt;= #{startTime}
              AND l.created_at &lt; #{endTime}
            <if test="excludeTest">
              AND EXISTS (SELECT 1 FROM member_user u WHERE u.id = l.user_id AND u.is_test = 0)
            </if>
            GROUP BY CAST(l.created_at AS DATE)
            </script>
            """)
    List<LoginActiveDailyRow> dailyLoginActiveStats(@Param("startTime") LocalDateTime startTime,
                                                    @Param("endTime") LocalDateTime endTime,
                                                    @Param("excludeTest") boolean excludeTest);

    @Select("""
            <script>
            SELECT u.id, u.account, u.phone
            FROM member_user u
            WHERE u.phone IS NOT NULL
              AND u.phone &lt;&gt; ''
            <if test="excludeTest"> AND u.is_test = 0</if>
            ORDER BY u.phone ASC, u.id ASC
            </script>
            """)
    List<MemberPhoneRow> listMemberPhones(@Param("excludeTest") boolean excludeTest);
}
