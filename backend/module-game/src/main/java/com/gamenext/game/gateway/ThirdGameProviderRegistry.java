package com.gamenext.game.gateway;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.game.entity.GameProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 三方游戏厂商适配器路由注册表。
 */
@Component
@RequiredArgsConstructor
public class ThirdGameProviderRegistry {

    private final List<ThirdGameProviderAdapter> adapters;

    public ThirdGameProviderAdapter getAdapter(GameProvider provider) {
        if (provider == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "三方厂商不存在");
        }
        for (ThirdGameProviderAdapter adapter : adapters) {
            if (adapter.supports(provider)) {
                return adapter;
            }
        }
        String walletMode = provider.getWalletMode() == null ? GameProvider.WALLET_SEAMLESS : provider.getWalletMode().toUpperCase();
        if (GameProvider.WALLET_SEAMLESS.equals(walletMode)) {
            return adapters.stream()
                    .filter(a -> StandardSeamlessProviderAdapter.ADAPTER_CODE.equals(a.providerCode()))
                    .findFirst()
                    .orElseThrow(() -> new BizException(ErrorCode.SYSTEM_ERROR, "未找到标准无缝适配器"));
        }
        throw new BizException(ErrorCode.BIZ_ERROR, "暂不支持该厂商适配器: " + provider.getProviderCode());
    }
}
