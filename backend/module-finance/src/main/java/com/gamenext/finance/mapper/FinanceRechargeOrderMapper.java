package com.gamenext.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.finance.entity.FinanceRechargeOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface FinanceRechargeOrderMapper extends BaseMapper<FinanceRechargeOrder> {

    @Update("""
            UPDATE finance_recharge_order
            SET status = #{targetStatus},
                audit_by = #{auditBy},
                audit_time = #{auditTime},
                remark = #{remark}
            WHERE id = #{id} AND status = 0
            """)
    int updateStatusIfPending(@Param("id") Long id,
                              @Param("targetStatus") int targetStatus,
                              @Param("auditBy") String auditBy,
                              @Param("auditTime") LocalDateTime auditTime,
                              @Param("remark") String remark);

    @Update("""
            UPDATE finance_recharge_order
            SET status = 3,
                remark = CASE WHEN remark IS NULL OR remark = '' THEN '支付超时自动关闭' ELSE remark END
            WHERE status = 0
              AND expire_time IS NOT NULL
              AND expire_time < #{now}
            """)
    int closeExpiredPendingOrders(@Param("now") LocalDateTime now);

    @Update("""
            UPDATE finance_recharge_order
            SET status = 1,
                third_party_order_no = #{thirdPartyOrderNo},
                pay_amount = #{payAmount},
                paid_time = #{paidTime},
                notify_status = 'SUCCESS',
                audit_by = #{auditBy},
                audit_time = #{auditTime},
                remark = #{remark}
            WHERE id = #{id} AND status = 0
            """)
    int markPaidByGatewayIfPending(@Param("id") Long id,
                                   @Param("thirdPartyOrderNo") String thirdPartyOrderNo,
                                   @Param("payAmount") BigDecimal payAmount,
                                   @Param("paidTime") LocalDateTime paidTime,
                                   @Param("auditBy") String auditBy,
                                   @Param("auditTime") LocalDateTime auditTime,
                                   @Param("remark") String remark);

    @Select("""
            SELECT COALESCE(SUM(amount), 0)
            FROM finance_recharge_order
            WHERE user_id = #{userId}
              AND status = 1
              AND audit_time >= #{dayStart}
              AND audit_time <= #{dayEnd}
            """)
    BigDecimal sumApprovedAmountInRange(@Param("userId") Long userId,
                                        @Param("dayStart") LocalDateTime dayStart,
                                        @Param("dayEnd") LocalDateTime dayEnd);

    @Select("""
            SELECT amount
            FROM finance_recharge_order
            WHERE user_id = #{userId}
              AND status = 1
            ORDER BY audit_time ASC, id ASC
            LIMIT 1
            """)
    BigDecimal selectFirstApprovedAmount(@Param("userId") Long userId);

    @Select("""
            SELECT COALESCE(audit_time, create_time)
            FROM finance_recharge_order
            WHERE user_id = #{userId}
              AND status = 1
            ORDER BY COALESCE(audit_time, create_time) ASC, id ASC
            LIMIT 1
            """)
    LocalDateTime selectFirstApprovedTime(@Param("userId") Long userId);

    @Select("""
            <script>
            SELECT user_id AS userId, COALESCE(SUM(amount), 0) AS totalAmount
            FROM finance_recharge_order
            WHERE status = 1
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    java.util.List<com.gamenext.common.api.UserAmountDTO> batchSumApprovedAmount(@Param("userIds") java.util.Collection<Long> userIds);

    @Select("""
            <script>
            SELECT COALESCE(SUM(amount), 0)
            FROM finance_recharge_order
            WHERE status = 1
              AND audit_time &gt;= #{startTime}
              AND audit_time &lt;= #{endTime}
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            </script>
            """)
    BigDecimal sumApprovedAmountByUsersBetween(@Param("userIds") java.util.Collection<Long> userIds,
                                               @Param("startTime") LocalDateTime startTime,
                                               @Param("endTime") LocalDateTime endTime);

    @Select("""
            SELECT channel_id AS channelId,
                   COUNT(*) AS totalCount,
                   SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END) AS successCount
            FROM finance_recharge_order
            WHERE channel_id IS NOT NULL
              AND create_time >= #{since}
            GROUP BY channel_id
            """)
    java.util.List<ChannelOrderStats> countRecentChannelStats(@Param("since") LocalDateTime since);

    @lombok.Data
    class ChannelOrderStats {
        private Long channelId;
        private Long totalCount;
        private Long successCount;
    }
}
