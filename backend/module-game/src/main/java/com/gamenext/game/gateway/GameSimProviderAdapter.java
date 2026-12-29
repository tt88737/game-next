package com.gamenext.game.gateway;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.game.dto.ThirdLaunchVO;
import com.gamenext.game.entity.GameProvider;
import org.springframework.stereotype.Component;

/**
 * 平台内置模拟厂商适配器（GAME_SIM）。
 */
@Component
public class GameSimProviderAdapter implements ThirdGameProviderAdapter {

    public static final String PROVIDER_CODE = "GAME_SIM";

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    @Override
    public String walletMode() {
        return GameProvider.WALLET_SEAMLESS;
    }

    @Override
    public ThirdLaunchVO launchGame(ThirdLaunchContext ctx) {
        ThirdLaunchVO vo = new ThirdLaunchVO();
        vo.setSessionId(ctx.getSessionId());
        vo.setGameCode(ctx.getCatalog().getGameCode());
        vo.setProviderCode(ctx.getProvider().getProviderCode());
        vo.setWalletMode(walletMode());
        vo.setMode(ctx.getMode());
        vo.setLaunchUrl("");
        vo.setSim(true);
        return vo;
    }

    @Override
    public ThirdCallbackCommand verifyAndParseCallback(ThirdCallbackContext ctx) {
        throw new BizException(ErrorCode.BIZ_ERROR, "GAME_SIM 为内置模拟厂商，不支持外部无缝回调");
    }
}
