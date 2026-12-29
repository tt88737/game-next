package com.gamenext.game.gateway.transfer;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.GameWinSettledEvent;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.game.entity.GameCategory;
import com.gamenext.game.entity.GameProvider;
import com.gamenext.game.entity.GameThirdCatalog;
import com.gamenext.game.entity.GameThirdPullCursor;
import com.gamenext.game.entity.GameThirdRound;
import com.gamenext.game.entity.GameThirdTransferOrder;
import com.gamenext.game.entity.GameThirdWalletBalance;
import com.gamenext.game.mapper.GameCategoryMapper;
import com.gamenext.game.mapper.GameProviderMapper;
import com.gamenext.game.mapper.GameThirdCatalogMapper;
import com.gamenext.game.mapper.GameThirdPullCursorMapper;
import com.gamenext.game.mapper.GameThirdRoundMapper;
import com.gamenext.game.mapper.GameThirdTransferOrderMapper;
import com.gamenext.game.mapper.GameThirdWalletBalanceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Transfer 三方游戏统一调度编排器：
 * 负责建号、查余额、上下分（联动本地钱包与场馆滞留余额表）、启动游戏、目录同步、游标拉单（幂等入库并发布领域事件）与连通性检测。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferGameOrchestrator {

    public static final String BIZ_TRANSFER_IN = "THIRD_TRANSFER_IN";
    public static final String BIZ_TRANSFER_OUT = "THIRD_TRANSFER_OUT";

    private final GameProviderMapper providerMapper;
    private final GameCategoryMapper categoryMapper;
    private final GameThirdCatalogMapper catalogMapper;
    private final GameThirdRoundMapper roundMapper;
    private final GameThirdPullCursorMapper pullCursorMapper;
    private final GameThirdTransferOrderMapper transferOrderMapper;
    private final GameThirdWalletBalanceMapper walletBalanceMapper;
    private final WalletMutationApi walletMutationApi;
    private final ApplicationEventPublisher eventPublisher;
    private final TransferGameRegistry registry;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public TransferContext buildContext(String providerCode) {
        String code = normalizeCode(providerCode);
        GameProvider provider = providerMapper.selectOne(
                new LambdaQueryWrapper<GameProvider>().eq(GameProvider::getProviderCode, code)
        );
        if (provider == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "三方厂商不存在: " + code);
        }
        return TransferContext.from(provider, objectMapper);
    }

    public boolean registerPlayer(String providerCode, Long userId) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        return adapter.registerPlayer(ctx, userId);
    }

    public BigDecimal getBalance(String providerCode, Long userId) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        return adapter.getBalance(ctx, userId);
    }

    public String launchGame(String providerCode, Long userId, String gameCode, String mode, String device, String returnUrl) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        return adapter.launchGame(ctx, userId, gameCode, mode, device, returnUrl);
    }

    public TransferConnectionResult testConnection(String providerCode) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        return adapter.testConnection(ctx);
    }

    public TransferResult checkTransfer(String providerCode, Long userId, String orderNo) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        return adapter.checkTransfer(ctx, userId, orderNo);
    }

    public Map<String, Object> syncGames(String providerCode) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);

        List<ThirdGameCatalogItem> items = adapter.syncGames(ctx);
        int syncedCount = 0;
        int createdCount = 0;
        int updatedCount = 0;

        if (items != null && !items.isEmpty()) {
            Set<String> validCategories = categoryMapper.selectList(null).stream()
                    .map(GameCategory::getCategoryCode)
                    .filter(StringUtils::hasText)
                    .map(s -> s.trim().toUpperCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            String fallbackCategory = validCategories.contains("SLOT") ? "SLOT"
                    : validCategories.stream().findFirst().orElse("SLOT");

            for (ThirdGameCatalogItem item : items) {
                if (item == null || !StringUtils.hasText(item.getGameCode())) {
                    continue;
                }
                String gameCode = truncate(item.getGameCode().trim().toUpperCase(Locale.ROOT), 64);
                String categoryCode = StringUtils.hasText(item.getCategoryCode())
                        ? item.getCategoryCode().trim().toUpperCase(Locale.ROOT)
                        : fallbackCategory;
                if (!validCategories.isEmpty() && !validCategories.contains(categoryCode)) {
                    categoryCode = fallbackCategory;
                }
                String externalId = truncate(StringUtils.hasText(item.getExternalGameId())
                        ? item.getExternalGameId().trim()
                        : gameCode, 128);
                String gameName = truncate(StringUtils.hasText(item.getGameName())
                        ? item.getGameName().trim()
                        : externalId, 128);
                String coverUrl = truncate(item.getCoverUrl() == null ? "" : item.getCoverUrl().trim(), 255);
                int supportDemo = item.getSupportDemo() == null ? 1 : item.getSupportDemo();
                String deviceType = StringUtils.hasText(item.getDeviceType())
                        ? item.getDeviceType().trim().toUpperCase(Locale.ROOT)
                        : "ALL";
                int status = item.getStatus() == null ? GameThirdCatalog.STATUS_NORMAL : item.getStatus();

                GameThirdCatalog existing = catalogMapper.selectOne(
                        new LambdaQueryWrapper<GameThirdCatalog>().eq(GameThirdCatalog::getGameCode, gameCode)
                );
                if (existing == null) {
                    GameThirdCatalog entity = new GameThirdCatalog();
                    entity.setGameCode(gameCode);
                    entity.setProviderCode(code);
                    entity.setCategoryCode(categoryCode);
                    entity.setGameName(gameName);
                    entity.setCoverUrl(coverUrl);
                    entity.setStatus(status);
                    entity.setSortOrder(100);
                    entity.setExternalGameId(externalId);
                    entity.setSupportDemo(supportDemo);
                    entity.setDeviceType(deviceType);
                    try {
                        catalogMapper.insert(entity);
                        createdCount++;
                    } catch (DuplicateKeyException ex) {
                        updatedCount++;
                    }
                } else {
                    existing.setProviderCode(code);
                    existing.setCategoryCode(categoryCode);
                    existing.setGameName(gameName);
                    if (StringUtils.hasText(coverUrl)) {
                        existing.setCoverUrl(coverUrl);
                    }
                    existing.setExternalGameId(externalId);
                    existing.setSupportDemo(supportDemo);
                    existing.setDeviceType(deviceType);
                    catalogMapper.updateById(existing);
                    updatedCount++;
                }
                syncedCount++;
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("providerCode", code);
        res.put("syncedCount", syncedCount);
        res.put("createdCount", createdCount);
        res.put("updatedCount", updatedCount);
        return res;
    }

    public Map<String, Object> pullOrders(String providerCode, LocalDateTime startTime, LocalDateTime endTime) {
        String code = normalizeCode(providerCode);
        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GameThirdPullCursor cursor = getOrCreateCursor(code, now);

        LocalDateTime effectiveEnd = endTime != null ? endTime : now;
        LocalDateTime effectiveStart = startTime != null
                ? startTime
                : (cursor.getLastPullTime() != null ? cursor.getLastPullTime() : effectiveEnd.minusMinutes(10));

        List<ThirdGameOrderItem> items;
        try {
            items = adapter.pullOrders(ctx, effectiveStart, effectiveEnd, cursor.getLastCursor());
        } catch (Exception ex) {
            updateCursorError(cursor, ex.getMessage(), now);
            throw ex;
        }

        int pulledCount = items == null ? 0 : items.size();
        int settledCount = 0;

        if (items != null) {
            for (ThirdGameOrderItem item : items) {
                if (persistPulledOrder(code, ctx.currency(), item, now)) {
                    settledCount++;
                }
            }
        }

        String nextCursor = effectiveEnd.toString();
        cursor.setLastPullTime(effectiveEnd);
        cursor.setLastCursor(truncate(nextCursor, 128));
        cursor.setStatus(GameThirdPullCursor.STATUS_OK);
        cursor.setLastError("");
        cursor.setUpdateTime(now);
        pullCursorMapper.updateById(cursor);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("providerCode", code);
        res.put("pulledCount", pulledCount);
        res.put("settledCount", settledCount);
        res.put("cursor", nextCursor);
        return res;
    }

    private boolean persistPulledOrder(String providerCode, String defaultCurrency, ThirdGameOrderItem item, LocalDateTime now) {
        if (item == null || !StringUtils.hasText(item.getRoundOrderNo()) || item.getUserId() == null) {
            return false;
        }
        String roundOrderNo = truncate(item.getRoundOrderNo().trim(), 64);
        GameThirdRound existing = roundMapper.selectOne(
                new LambdaQueryWrapper<GameThirdRound>().eq(GameThirdRound::getRoundOrderNo, roundOrderNo)
        );
        if (existing != null) {
            return false;
        }

        BigDecimal betAmount = (item.getBetAmount() == null ? BigDecimal.ZERO : item.getBetAmount())
                .abs().setScale(4, RoundingMode.HALF_UP);
        BigDecimal winAmount = (item.getWinAmount() == null ? BigDecimal.ZERO : item.getWinAmount())
                .max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        BigDecimal validBetAmount = (item.getValidBetAmount() == null ? betAmount : item.getValidBetAmount())
                .abs().setScale(4, RoundingMode.HALF_UP);
        String gameCode = truncate(StringUtils.hasText(item.getGameCode())
                ? item.getGameCode().trim().toUpperCase(Locale.ROOT)
                : providerCode + "_UNKNOWN", 64);
        String outcome = StringUtils.hasText(item.getOutcome())
                ? item.getOutcome().trim().toUpperCase(Locale.ROOT)
                : (winAmount.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE");
        String currency = StringUtils.hasText(item.getCurrency())
                ? item.getCurrency().trim().toUpperCase(Locale.ROOT)
                : defaultCurrency;

        GameThirdRound round = new GameThirdRound();
        round.setRoundOrderNo(roundOrderNo);
        round.setUserId(item.getUserId());
        round.setGameCode(gameCode);
        round.setProviderCode(providerCode);
        round.setBetAmount(betAmount);
        round.setWinAmount(winAmount);
        round.setOutcome(outcome);
        round.setStatus(GameThirdRound.STATUS_SETTLED);
        round.setExternalRoundId(truncate(item.getExternalRoundId(), 128));
        round.setExternalTxId(truncate(item.getExternalTxId(), 128));
        round.setValidBetAmount(validBetAmount);
        round.setCurrency(truncate(currency, 16));
        round.setSettleTime(item.getSettleTime() != null ? item.getSettleTime() : now);
        round.setRawPayload(item.getRawPayload());
        round.setCreateTime(item.getBetTime() != null ? item.getBetTime() : now);

        try {
            roundMapper.insert(round);
        } catch (DuplicateKeyException ex) {
            return false;
        }

        eventPublisher.publishEvent(new BetSettledEvent(roundOrderNo, item.getUserId(), gameCode, validBetAmount));
        if (winAmount.compareTo(BigDecimal.ZERO) > 0) {
            eventPublisher.publishEvent(new GameWinSettledEvent(roundOrderNo, item.getUserId(), gameCode, betAmount, winAmount));
        }
        return true;
    }

    public TransferResult transferIn(String providerCode, Long userId, BigDecimal amount, String orderNo) {
        String code = normalizeCode(providerCode);
        if (userId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "userId 不能为空");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "上分金额必须大于 0");
        }
        BigDecimal normalizedAmount = amount.setScale(4, RoundingMode.HALF_UP);
        String finalOrderNo = StringUtils.hasText(orderNo) ? orderNo.trim() : nextOrderNo("TRIN");

        GameThirdTransferOrder existing = transferOrderMapper.selectOne(
                new LambdaQueryWrapper<GameThirdTransferOrder>().eq(GameThirdTransferOrder::getOrderNo, finalOrderNo)
        );
        if (existing != null) {
            return fromOrder(existing);
        }

        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // 第一阶段：事务内原子扣减本地钱包并落处理中订单
        GameThirdTransferOrder order = transactionTemplate.execute(status -> {
            walletMutationApi.deductBalance(userId, BIZ_TRANSFER_IN, finalOrderNo, normalizedAmount, "转入三方场馆:" + code);
            GameThirdTransferOrder entity = new GameThirdTransferOrder();
            entity.setOrderNo(finalOrderNo);
            entity.setUserId(userId);
            entity.setProviderCode(code);
            entity.setDirection(GameThirdTransferOrder.DIR_IN);
            entity.setAmount(normalizedAmount);
            entity.setStatus(GameThirdTransferOrder.STATUS_PROCESSING);
            entity.setExternalTxId("");
            entity.setErrorMsg("");
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            transferOrderMapper.insert(entity);
            return entity;
        });

        // 第二阶段：事务外调用三方建号与上分接口
        TransferResult result;
        try {
            adapter.registerPlayer(ctx, userId);
            result = adapter.deposit(ctx, userId, normalizedAmount, finalOrderNo);
        } catch (Exception ex) {
            log.warn("[{}] transferIn 调用异常 orderNo={}: {}", code, finalOrderNo, ex.getMessage());
            result = TransferResult.pending(finalOrderNo, "", normalizedAmount, ex.getMessage(), "");
        }

        TransferResult finalResult = result;
        transactionTemplate.executeWithoutResult(status -> {
            LocalDateTime updateAt = LocalDateTime.now(ZoneOffset.UTC);
            if (finalResult.isSuccess()) {
                order.setStatus(GameThirdTransferOrder.STATUS_SUCCESS);
                order.setExternalTxId(truncate(finalResult.getExternalTxId(), 128));
                order.setErrorMsg("");
                order.setUpdateTime(updateAt);
                transferOrderMapper.updateById(order);
                adjustThirdWalletBalance(userId, code, normalizedAmount, updateAt);
            } else if (TransferResult.STATUS_PENDING.equals(finalResult.getStatus())) {
                order.setStatus(GameThirdTransferOrder.STATUS_PROCESSING);
                order.setExternalTxId(truncate(finalResult.getExternalTxId(), 128));
                order.setErrorMsg(truncate(finalResult.getMessage(), 512));
                order.setUpdateTime(updateAt);
                transferOrderMapper.updateById(order);
            } else {
                order.setStatus(GameThirdTransferOrder.STATUS_FAILED);
                order.setErrorMsg(truncate(finalResult.getMessage(), 512));
                order.setUpdateTime(updateAt);
                transferOrderMapper.updateById(order);
                walletMutationApi.refundForCancel(userId, finalOrderNo, normalizedAmount, "转入三方失败退款:" + code);
            }
        });
        return finalResult;
    }

    public TransferResult transferOut(String providerCode, Long userId, BigDecimal amount, String orderNo) {
        String code = normalizeCode(providerCode);
        if (userId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "userId 不能为空");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "下分金额必须大于 0");
        }
        BigDecimal normalizedAmount = amount.setScale(4, RoundingMode.HALF_UP);
        String finalOrderNo = StringUtils.hasText(orderNo) ? orderNo.trim() : nextOrderNo("TROUT");

        GameThirdTransferOrder existing = transferOrderMapper.selectOne(
                new LambdaQueryWrapper<GameThirdTransferOrder>().eq(GameThirdTransferOrder::getOrderNo, finalOrderNo)
        );
        if (existing != null) {
            return fromOrder(existing);
        }

        TransferGameAdapter adapter = registry.getAdapter(code);
        TransferContext ctx = buildContext(code);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        GameThirdTransferOrder order = new GameThirdTransferOrder();
        order.setOrderNo(finalOrderNo);
        order.setUserId(userId);
        order.setProviderCode(code);
        order.setDirection(GameThirdTransferOrder.DIR_OUT);
        order.setAmount(normalizedAmount);
        order.setStatus(GameThirdTransferOrder.STATUS_PROCESSING);
        order.setExternalTxId("");
        order.setErrorMsg("");
        order.setCreateTime(now);
        order.setUpdateTime(now);
        transferOrderMapper.insert(order);

        TransferResult result;
        try {
            result = adapter.withdraw(ctx, userId, normalizedAmount, finalOrderNo);
        } catch (Exception ex) {
            log.warn("[{}] transferOut 调用异常 orderNo={}: {}", code, finalOrderNo, ex.getMessage());
            result = TransferResult.pending(finalOrderNo, "", normalizedAmount, ex.getMessage(), "");
        }

        TransferResult finalResult = result;
        transactionTemplate.executeWithoutResult(status -> {
            LocalDateTime updateAt = LocalDateTime.now(ZoneOffset.UTC);
            if (finalResult.isSuccess()) {
                order.setStatus(GameThirdTransferOrder.STATUS_SUCCESS);
                order.setExternalTxId(truncate(finalResult.getExternalTxId(), 128));
                order.setErrorMsg("");
                order.setUpdateTime(updateAt);
                transferOrderMapper.updateById(order);
                walletMutationApi.creditBonus(userId, BIZ_TRANSFER_OUT, finalOrderNo, normalizedAmount, BigDecimal.ZERO, "三方场馆转出:" + code);
                adjustThirdWalletBalance(userId, code, normalizedAmount.negate(), updateAt);
            } else if (TransferResult.STATUS_PENDING.equals(finalResult.getStatus())) {
                order.setStatus(GameThirdTransferOrder.STATUS_PROCESSING);
                order.setExternalTxId(truncate(finalResult.getExternalTxId(), 128));
                order.setErrorMsg(truncate(finalResult.getMessage(), 512));
                order.setUpdateTime(updateAt);
                transferOrderMapper.updateById(order);
            } else {
                order.setStatus(GameThirdTransferOrder.STATUS_FAILED);
                order.setErrorMsg(truncate(finalResult.getMessage(), 512));
                order.setUpdateTime(updateAt);
                transferOrderMapper.updateById(order);
            }
        });
        return finalResult;
    }

    private void adjustThirdWalletBalance(Long userId, String providerCode, BigDecimal delta, LocalDateTime now) {
        GameThirdWalletBalance record = walletBalanceMapper.selectOne(
                new LambdaQueryWrapper<GameThirdWalletBalance>()
                        .eq(GameThirdWalletBalance::getUserId, userId)
                        .eq(GameThirdWalletBalance::getProviderCode, providerCode)
        );
        if (record == null) {
            BigDecimal initial = delta.compareTo(BigDecimal.ZERO) > 0 ? delta : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            GameThirdWalletBalance entity = new GameThirdWalletBalance();
            entity.setUserId(userId);
            entity.setProviderCode(providerCode);
            entity.setBalance(initial);
            entity.setUpdateTime(now);
            try {
                walletBalanceMapper.insert(entity);
            } catch (DuplicateKeyException ex) {
                GameThirdWalletBalance reload = walletBalanceMapper.selectOne(
                        new LambdaQueryWrapper<GameThirdWalletBalance>()
                                .eq(GameThirdWalletBalance::getUserId, userId)
                                .eq(GameThirdWalletBalance::getProviderCode, providerCode)
                );
                if (reload != null) {
                    BigDecimal next = reload.getBalance().add(delta).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
                    reload.setBalance(next);
                    reload.setUpdateTime(now);
                    walletBalanceMapper.updateById(reload);
                }
            }
            return;
        }
        BigDecimal current = record.getBalance() == null ? BigDecimal.ZERO : record.getBalance();
        BigDecimal next = current.add(delta).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        record.setBalance(next);
        record.setUpdateTime(now);
        walletBalanceMapper.updateById(record);
    }

    private GameThirdPullCursor getOrCreateCursor(String providerCode, LocalDateTime now) {
        GameThirdPullCursor cursor = pullCursorMapper.selectOne(
                new LambdaQueryWrapper<GameThirdPullCursor>().eq(GameThirdPullCursor::getProviderCode, providerCode)
        );
        if (cursor != null) {
            return cursor;
        }
        GameThirdPullCursor created = new GameThirdPullCursor();
        created.setProviderCode(providerCode);
        created.setLastCursor("");
        created.setStatus(GameThirdPullCursor.STATUS_OK);
        created.setLastError("");
        created.setUpdateTime(now);
        try {
            pullCursorMapper.insert(created);
            return created;
        } catch (DuplicateKeyException ex) {
            return pullCursorMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdPullCursor>().eq(GameThirdPullCursor::getProviderCode, providerCode)
            );
        }
    }

    private void updateCursorError(GameThirdPullCursor cursor, String message, LocalDateTime now) {
        cursor.setStatus(GameThirdPullCursor.STATUS_ERROR);
        cursor.setLastError(truncate(message, 512));
        cursor.setUpdateTime(now);
        pullCursorMapper.updateById(cursor);
    }

    private TransferResult fromOrder(GameThirdTransferOrder order) {
        String statusStr = switch (order.getStatus() == null ? 0 : order.getStatus()) {
            case GameThirdTransferOrder.STATUS_SUCCESS -> TransferResult.STATUS_SUCCESS;
            case GameThirdTransferOrder.STATUS_FAILED -> TransferResult.STATUS_FAILED;
            default -> TransferResult.STATUS_PENDING;
        };
        return TransferResult.builder()
                .success(TransferResult.STATUS_SUCCESS.equals(statusStr))
                .status(statusStr)
                .orderNo(order.getOrderNo())
                .externalTxId(order.getExternalTxId())
                .amount(order.getAmount())
                .message(order.getErrorMsg())
                .build();
    }

    private String normalizeCode(String providerCode) {
        if (!StringUtils.hasText(providerCode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "providerCode 不能为空");
        }
        return providerCode.trim().toUpperCase(Locale.ROOT);
    }

    private String nextOrderNo(String prefix) {
        return prefix + System.currentTimeMillis() + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String truncate(String val, int maxLen) {
        if (val == null) {
            return "";
        }
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
