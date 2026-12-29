package com.gamenext.common.api;

import java.math.BigDecimal;

/**
 * 钱包资金变更契约（由 module-finance 实现，供 module-game 在本地事务内调用）。
 */
public interface WalletMutationApi {

    /**
     * 下注原子扣款：校验并扣减可用余额 betAmount，同时原子扣减打码量（最少减至 0），并记录账变流水。
     *
     * @param userId        会员 ID
     * @param orderNo       业务注单号
     * @param betAmount     扣减余额（正数）
     * @param realBetAmount 有效打码扣减额（非负数）
     * @param remark        流水备注
     */
    void deductForBet(Long userId, String orderNo, BigDecimal betAmount, BigDecimal realBetAmount, String remark);

    /**
     * 中奖原子派奖：增加可用余额 winAmount 并记录账变流水。
     *
     * @param userId    会员 ID
     * @param orderNo   业务注单号
     * @param winAmount 派奖金额（大于 0 时入账）
     * @param remark    流水备注
     */
    void creditForWin(Long userId, String orderNo, BigDecimal winAmount, String remark);

    /**
     * 游戏撤单退款：将已扣除的下注金额退回可用余额，并记录账变流水。
     *
     * @param userId  会员 ID
     * @param orderNo 业务注单号
     * @param amount  退款金额（大于 0 时入账）
     * @param remark  流水备注
     */
    void refundForCancel(Long userId, String orderNo, BigDecimal amount, String remark);

    /**
     * 奖励/返佣/洗码统一入账：增加可用余额、按倍数增加剩余打码量，并写入不可变账变流水。
     *
     * @param userId           会员 ID
     * @param bizType          业务类型（如 AGENT_REBATE / VIP_REWARD / WASH_REBATE）
     * @param orderNo          业务单号
     * @param amount           入账金额（必须大于 0）
     * @param turnoverMultiple 打码倍数（非负数，如 1 表示 1x 打码）
     * @param remark           流水备注
     */
    void creditBonus(Long userId, String bizType, String orderNo, BigDecimal amount, BigDecimal turnoverMultiple, String remark);

    /**
     * 通用可用余额原子扣款（如代理自建礼包码），并写入不可变账变流水。
     *
     * @param userId  会员 ID
     * @param bizType 业务类型
     * @param orderNo 业务单号
     * @param amount  扣款金额（必须大于 0）
     * @param remark  流水备注
     */
    void deductBalance(Long userId, String bizType, String orderNo, BigDecimal amount, String remark);
}
