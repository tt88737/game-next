package com.gamenext.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.common.api.UserAmountDTO;
import com.gamenext.finance.entity.FinanceWalletLedger;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface FinanceWalletLedgerMapper extends BaseMapper<FinanceWalletLedger> {

    @Select("""
            SELECT user_id AS userId, COALESCE(SUM(delta), 0) AS totalAmount
            FROM finance_wallet_ledger
            WHERE delta > 0
              AND create_time >= #{since}
              AND biz_type NOT IN ('RECHARGE', 'MANUAL_ADD', 'WITHDRAW_REJECT_REFUND', 'GAME_WIN', 'SAFE_OUT')
            GROUP BY user_id
            """)
    List<UserAmountDTO> sumBonusSince(@Param("since") LocalDateTime since);
}
