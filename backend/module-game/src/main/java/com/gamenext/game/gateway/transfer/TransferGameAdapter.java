package com.gamenext.game.gateway.transfer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 三方游戏 Transfer 转账钱包厂商适配器统一接口。
 */
public interface TransferGameAdapter {

    String providerCode();

    boolean registerPlayer(TransferContext ctx, Long userId);

    BigDecimal getBalance(TransferContext ctx, Long userId);

    TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo);

    TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo);

    TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo);

    String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl);

    List<ThirdGameCatalogItem> syncGames(TransferContext ctx);

    List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor);

    default TransferConnectionResult testConnection(TransferContext ctx) {
        if (ctx != null && ctx.isDryRun()) {
            return TransferConnectionResult.success(providerCode(), 0L, "dryRun 模式模拟连通成功");
        }
        return TransferConnectionResult.failure(providerCode(), 0L, "当前适配器未实现连通性检测");
    }
}
