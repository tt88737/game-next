package com.gamenext.common.api;

/**
 * 钱包初始化契约（由 module-finance 实现，供 module-member 注册时调用）。
 */
public interface WalletInitApi {

    /**
     * 为新注册会员初始化零余额钱包。
     */
    void initWallet(Long userId);
}
