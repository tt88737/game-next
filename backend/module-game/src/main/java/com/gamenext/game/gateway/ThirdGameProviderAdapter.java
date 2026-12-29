package com.gamenext.game.gateway;

import com.gamenext.game.dto.ThirdLaunchVO;
import com.gamenext.game.entity.GameProvider;

/**
 * 三方游戏厂商适配器 SPI。
 */
public interface ThirdGameProviderAdapter {

    /**
     * 适配器标识（与 game_provider.provider_code 对应；STANDARD_SEAMLESS 作为通用无缝适配器兜底）。
     */
    String providerCode();

    /**
     * 钱包模式：SEAMLESS / TRANSFER。
     */
    String walletMode();

    /**
     * 是否支持该厂商配置。
     */
    default boolean supports(GameProvider provider) {
        return provider != null && providerCode().equalsIgnoreCase(provider.getProviderCode());
    }

    /**
     * 构建三方游戏启动地址。
     */
    ThirdLaunchVO launchGame(ThirdLaunchContext ctx);

    /**
     * 验签、防重放并解析三方无缝回调报文。
     */
    ThirdCallbackCommand verifyAndParseCallback(ThirdCallbackContext ctx);
}
