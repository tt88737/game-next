package com.gamenext.common.api;

/**
 * 跨模块补签卡资产操作契约（由 module-member 实现，操作 member_user.makeup_cards）。
 */
public interface MakeupCardApi {

    /**
     * 查询会员当前剩余补签卡数量。
     */
    int getCardBalance(Long userId);

    /**
     * 原子增加补签卡数量，返回变更后余额。
     */
    int incrementCards(Long userId, int delta);

    /**
     * 若余额充足则原子扣减 1 张补签卡，返回扣减后余额；若余额不足返回 null。
     */
    Integer deductOneCardIfSufficient(Long userId);
}
