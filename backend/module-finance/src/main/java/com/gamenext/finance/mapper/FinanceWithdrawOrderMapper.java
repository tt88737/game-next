package com.gamenext.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.finance.entity.FinanceWithdrawOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface FinanceWithdrawOrderMapper extends BaseMapper<FinanceWithdrawOrder> {

    @Update("""
            UPDATE finance_withdraw_order
            SET status = #{targetStatus},
                audit_by = #{auditBy},
                audit_time = #{auditTime},
                remark = #{remark}
            WHERE id = #{id}
              AND status = 0
              AND (lock_admin_id IS NULL OR lock_admin_id = #{adminId})
            """)
    int updateStatusIfPendingAndUnlockedOrMine(@Param("id") Long id,
                                               @Param("targetStatus") int targetStatus,
                                               @Param("auditBy") String auditBy,
                                               @Param("auditTime") LocalDateTime auditTime,
                                               @Param("remark") String remark,
                                               @Param("adminId") Long adminId);

    @Update("""
            UPDATE finance_withdraw_order
            SET status = 3,
                channel_id = #{channelId},
                channel_code = #{channelCode},
                payout_status = 'PROCESSING',
                payout_error_msg = '',
                audit_by = #{auditBy},
                audit_time = #{auditTime},
                remark = #{remark}
            WHERE id = #{id}
              AND status IN (0, 5)
              AND (lock_admin_id IS NULL OR lock_admin_id = #{adminId})
            """)
    int markPayingIfPendingOrFailedAndUnlockedOrMine(@Param("id") Long id,
                                                     @Param("channelId") Long channelId,
                                                     @Param("channelCode") String channelCode,
                                                     @Param("auditBy") String auditBy,
                                                     @Param("auditTime") LocalDateTime auditTime,
                                                     @Param("remark") String remark,
                                                     @Param("adminId") Long adminId);

    @Update("""
            UPDATE finance_withdraw_order
            SET status = 4,
                third_party_order_no = #{thirdPartyOrderNo},
                payout_status = 'SUCCESS',
                payout_error_msg = '',
                paid_time = #{paidTime}
            WHERE id = #{id}
              AND status = 3
            """)
    int markPaidIfPaying(@Param("id") Long id,
                         @Param("thirdPartyOrderNo") String thirdPartyOrderNo,
                         @Param("paidTime") LocalDateTime paidTime);

    @Update("""
            UPDATE finance_withdraw_order
            SET status = 5,
                third_party_order_no = COALESCE(#{thirdPartyOrderNo}, third_party_order_no),
                payout_status = 'FAILED',
                payout_error_msg = #{errorMsg}
            WHERE id = #{id}
              AND status = 3
            """)
    int markPayFailedIfPaying(@Param("id") Long id,
                              @Param("thirdPartyOrderNo") String thirdPartyOrderNo,
                              @Param("errorMsg") String errorMsg);

    @Update("""
            UPDATE finance_withdraw_order
            SET status = 2,
                audit_by = #{auditBy},
                audit_time = #{auditTime},
                remark = #{remark}
            WHERE id = #{id}
              AND status IN (0, 5)
              AND (lock_admin_id IS NULL OR lock_admin_id = #{adminId})
            """)
    int rejectIfPendingOrFailedAndUnlockedOrMine(@Param("id") Long id,
                                                 @Param("auditBy") String auditBy,
                                                 @Param("auditTime") LocalDateTime auditTime,
                                                 @Param("remark") String remark,
                                                 @Param("adminId") Long adminId);

    @Update("""
            UPDATE finance_withdraw_order
            SET lock_admin_id = #{adminId},
                lock_admin_name = #{adminName},
                locked_at = #{lockedAt}
            WHERE id = #{id}
              AND status = 0
              AND (lock_admin_id IS NULL OR lock_admin_id = #{adminId})
            """)
    int lockIfAvailable(@Param("id") Long id,
                        @Param("adminId") Long adminId,
                        @Param("adminName") String adminName,
                        @Param("lockedAt") LocalDateTime lockedAt);

    @Update("""
            UPDATE finance_withdraw_order
            SET lock_admin_id = NULL,
                lock_admin_name = NULL,
                locked_at = NULL
            WHERE id = #{id}
              AND status = 0
            """)
    int unlockById(@Param("id") Long id);

    @Update("""
            UPDATE finance_withdraw_order
            SET lock_admin_id = NULL,
                lock_admin_name = NULL,
                locked_at = NULL
            WHERE status = 0
              AND lock_admin_id IS NOT NULL
              AND locked_at IS NOT NULL
              AND locked_at < #{expireBefore}
            """)
    int releaseExpiredLocks(@Param("expireBefore") LocalDateTime expireBefore);
}
