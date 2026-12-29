package com.gamenext.game.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.api.WalletSnapshotDTO;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.GameWinSettledEvent;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.game.entity.GameProvider;
import com.gamenext.game.entity.GameThirdRound;
import com.gamenext.game.entity.GameThirdTx;
import com.gamenext.game.entity.ThirdApiErrorLog;
import com.gamenext.game.gateway.ThirdCallbackCommand;
import com.gamenext.game.gateway.ThirdCallbackContext;
import com.gamenext.game.gateway.ThirdGameProviderAdapter;
import com.gamenext.game.gateway.ThirdGameProviderRegistry;
import com.gamenext.game.mapper.GameProviderMapper;
import com.gamenext.game.mapper.GameThirdRoundMapper;
import com.gamenext.game.mapper.GameThirdTxMapper;
import com.gamenext.game.mapper.ThirdApiErrorLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GameSeamlessCallbackService {

    private final GameProviderMapper providerMapper;
    private final GameThirdRoundMapper roundMapper;
    private final GameThirdTxMapper thirdTxMapper;
    private final ThirdApiErrorLogMapper errorLogMapper;
    private final ThirdGameProviderRegistry providerRegistry;
    private final ThirdGameService thirdGameService;
    private final WalletQueryApi walletQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final PlatformTransactionManager transactionManager;

    public Map<String, Object> handleCallback(String providerCode,
                                              String action,
                                              String clientIp,
                                              String requestUrl,
                                              String rawBody,
                                              Map<String, String> headers) {
        long startNs = System.nanoTime();
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String normProvider = providerCode == null ? "" : providerCode.trim().toUpperCase();
        String normAction = action == null ? "" : action.trim().toLowerCase();
        Long resolvedUserId = null;
        String roundOrderNo = "";

        try {
            GameProvider provider = providerMapper.selectOne(
                    new LambdaQueryWrapper<GameProvider>()
                            .eq(GameProvider::getProviderCode, normProvider)
            );
            if (provider == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "三方厂商不存在: " + normProvider);
            }
            if (!Objects.equals(provider.getStatus(), GameProvider.STATUS_ENABLED)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "三方厂商已停用: " + normProvider);
            }

            ThirdGameProviderAdapter adapter = providerRegistry.getAdapter(provider);
            ThirdCallbackCommand cmd = adapter.verifyAndParseCallback(ThirdCallbackContext.builder()
                    .providerCode(normProvider)
                    .action(normAction)
                    .clientIp(clientIp)
                    .rawBody(rawBody)
                    .headers(headers)
                    .provider(provider)
                    .build());

            Long userId = cmd.getUserId();
            if (userId == null && StringUtils.hasText(cmd.getSessionId())) {
                userId = thirdGameService.resolveSessionUserId(cmd.getSessionId());
            }
            if (userId == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "回调缺少有效的 userId 或 sessionId");
            }
            resolvedUserId = userId;
            memberQueryApi.getRequiredActiveMember(userId);

            String currency = StringUtils.hasText(cmd.getCurrency())
                    ? cmd.getCurrency()
                    : (StringUtils.hasText(provider.getCurrency()) ? provider.getCurrency() : "BRL");

            if ("balance".equals(normAction)) {
                BigDecimal balance = queryBalance(userId);
                return buildSuccessResponse(normAction, userId, null, balance, currency, false);
            }

            if (!StringUtils.hasText(cmd.getExternalTxId())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "回调缺少 externalTxId");
            }
            roundOrderNo = resolveRoundOrderNo(cmd);

            // 1. 快速幂等检查
            GameThirdTx existingTx = findTx(normProvider, cmd.getExternalTxId());
            if (existingTx != null && Objects.equals(existingTx.getStatus(), GameThirdTx.STATUS_SUCCESS)
                    && StringUtils.hasText(existingTx.getResponsePayload())) {
                return parseSnapshot(existingTx.getResponsePayload());
            }

            // 2. 事务内原子执行
            TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
            Long finalUserId = userId;
            String finalRoundOrderNo = roundOrderNo;
            try {
                return txTemplate.execute(status -> executeTxInTransaction(
                        normProvider, normAction, finalUserId, finalRoundOrderNo, currency, rawBody, cmd));
            } catch (DuplicateKeyException dupEx) {
                GameThirdTx concurrentTx = findTx(normProvider, cmd.getExternalTxId());
                if (concurrentTx != null && StringUtils.hasText(concurrentTx.getResponsePayload())) {
                    return parseSnapshot(concurrentTx.getResponsePayload());
                }
                throw new BizException(ErrorCode.DUPLICATE_DATA, "交易已处理，请勿重复回调");
            }
        } catch (BizException ex) {
            recordErrorLog(normProvider, normAction, requestUrl, traceId, resolvedUserId, roundOrderNo,
                    400, String.valueOf(ex.getCode()), ex.getMessage(), rawBody, startNs);
            throw ex;
        } catch (Exception ex) {
            recordErrorLog(normProvider, normAction, requestUrl, traceId, resolvedUserId, roundOrderNo,
                    500, "INTERNAL_ERROR", ex.getMessage(), rawBody, startNs);
            throw ex;
        }
    }

    private Map<String, Object> executeTxInTransaction(String providerCode,
                                                       String action,
                                                       Long userId,
                                                       String roundOrderNo,
                                                       String currency,
                                                       String rawBody,
                                                       ThirdCallbackCommand cmd) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String gameCode = StringUtils.hasText(cmd.getGameCode()) ? cmd.getGameCode().trim().toUpperCase() : "UNKNOWN";

        GameThirdTx tx = new GameThirdTx();
        tx.setProviderCode(providerCode);
        tx.setExternalTxId(cmd.getExternalTxId());
        tx.setRoundOrderNo(roundOrderNo);
        tx.setExternalRoundId(cmd.getExternalRoundId() == null ? roundOrderNo : cmd.getExternalRoundId());
        tx.setUserId(userId);
        tx.setGameCode(gameCode);
        tx.setAction(action);
        tx.setAmount(positiveOrZero(cmd.getAmount()));
        tx.setBalanceAfter(BigDecimal.ZERO);
        tx.setStatus(GameThirdTx.STATUS_SUCCESS);
        tx.setRequestPayload(truncate(rawBody, 4000));
        tx.setCreateTime(now);
        thirdTxMapper.insert(tx);

        switch (action) {
            case "bet" -> handleBet(providerCode, userId, roundOrderNo, gameCode, currency, rawBody, cmd, now);
            case "settle" -> handleSettle(providerCode, userId, roundOrderNo, gameCode, currency, rawBody, cmd, now);
            case "bet_and_settle" -> handleBetAndSettle(providerCode, userId, roundOrderNo, gameCode, currency, rawBody, cmd, now);
            case "cancel" -> handleCancel(providerCode, userId, roundOrderNo, gameCode, currency, rawBody, cmd, now);
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的回调动作: " + action);
        }

        BigDecimal balanceAfter = queryBalance(userId);
        Map<String, Object> response = buildSuccessResponse(action, userId, cmd.getExternalTxId(), balanceAfter, currency, false);
        tx.setBalanceAfter(balanceAfter);
        tx.setResponsePayload(writeJson(response));
        thirdTxMapper.updateById(tx);
        return response;
    }

    private void handleBet(String providerCode,
                           Long userId,
                           String roundOrderNo,
                           String gameCode,
                           String currency,
                           String rawBody,
                           ThirdCallbackCommand cmd,
                           LocalDateTime now) {
        BigDecimal betAmount = positiveAmount(cmd.getAmount() != null ? cmd.getAmount() : cmd.getBetAmount(), "下注金额必须大于 0");
        walletMutationApi.deductForBet(userId, roundOrderNo, betAmount, betAmount, "三方游戏下注:" + gameCode);

        GameThirdRound round = findRound(roundOrderNo, providerCode, cmd.getExternalRoundId());
        if (round == null) {
            round = new GameThirdRound();
            round.setRoundOrderNo(roundOrderNo);
            round.setUserId(userId);
            round.setGameCode(gameCode);
            round.setProviderCode(providerCode);
            round.setBetAmount(betAmount);
            round.setWinAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            round.setValidBetAmount(betAmount);
            round.setOutcome("PENDING");
            round.setStatus(GameThirdRound.STATUS_IN_PROGRESS);
            round.setExternalRoundId(cmd.getExternalRoundId());
            round.setExternalTxId(cmd.getExternalTxId());
            round.setSessionId(cmd.getSessionId());
            round.setCurrency(currency);
            round.setRawPayload(truncate(rawBody, 4000));
            round.setCreateTime(now);
            roundMapper.insert(round);
        } else {
            if (Objects.equals(round.getStatus(), GameThirdRound.STATUS_CANCELLED)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该局已取消，无法继续下注");
            }
            round.setBetAmount(round.getBetAmount().add(betAmount).setScale(4, RoundingMode.HALF_UP));
            round.setValidBetAmount(round.getBetAmount());
            round.setExternalTxId(cmd.getExternalTxId());
            round.setRawPayload(truncate(rawBody, 4000));
            roundMapper.updateById(round);
        }
    }

    private void handleSettle(String providerCode,
                              Long userId,
                              String roundOrderNo,
                              String gameCode,
                              String currency,
                              String rawBody,
                              ThirdCallbackCommand cmd,
                              LocalDateTime now) {
        GameThirdRound round = findRound(roundOrderNo, providerCode, cmd.getExternalRoundId());
        if (round != null && Objects.equals(round.getStatus(), GameThirdRound.STATUS_CANCELLED)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该局已撤单取消，无法结算");
        }
        BigDecimal winAmount = positiveOrZero(cmd.getWinAmount() != null ? cmd.getWinAmount() : cmd.getAmount());
        if (winAmount.compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.creditForWin(userId, roundOrderNo, winAmount, "三方游戏派奖:" + gameCode);
        }
        if (round == null) {
            BigDecimal betAmount = positiveOrZero(cmd.getBetAmount());
            BigDecimal validBet = cmd.getValidBetAmount() != null ? positiveOrZero(cmd.getValidBetAmount()) : betAmount;
            round = new GameThirdRound();
            round.setRoundOrderNo(roundOrderNo);
            round.setUserId(userId);
            round.setGameCode(gameCode);
            round.setProviderCode(providerCode);
            round.setBetAmount(betAmount);
            round.setWinAmount(winAmount);
            round.setValidBetAmount(validBet);
            round.setOutcome(winAmount.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE");
            round.setStatus(GameThirdRound.STATUS_SETTLED);
            round.setExternalRoundId(cmd.getExternalRoundId());
            round.setExternalTxId(cmd.getExternalTxId());
            round.setSessionId(cmd.getSessionId());
            round.setCurrency(currency);
            round.setSettleTime(now);
            round.setRawPayload(truncate(rawBody, 4000));
            round.setCreateTime(now);
            roundMapper.insert(round);
        } else {
            BigDecimal totalWin = positiveOrZero(round.getWinAmount()).add(winAmount).setScale(4, RoundingMode.HALF_UP);
            BigDecimal validBet = cmd.getValidBetAmount() != null
                    ? positiveOrZero(cmd.getValidBetAmount())
                    : positiveOrZero(round.getBetAmount());
            round.setWinAmount(totalWin);
            round.setValidBetAmount(validBet);
            round.setOutcome(totalWin.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE");
            round.setStatus(GameThirdRound.STATUS_SETTLED);
            round.setExternalTxId(cmd.getExternalTxId());
            round.setSettleTime(now);
            round.setRawPayload(truncate(rawBody, 4000));
            roundMapper.updateById(round);
        }

        BigDecimal eventValidBet = positiveOrZero(round.getValidBetAmount());
        if (eventValidBet.compareTo(BigDecimal.ZERO) > 0) {
            eventPublisher.publishEvent(new BetSettledEvent(round.getRoundOrderNo(), userId, round.getGameCode(), eventValidBet));
        }
        BigDecimal eventBetAmount = positiveOrZero(round.getBetAmount());
        if (winAmount.compareTo(BigDecimal.ZERO) > 0 && eventBetAmount.compareTo(BigDecimal.ZERO) > 0) {
            eventPublisher.publishEvent(new GameWinSettledEvent(
                    round.getRoundOrderNo(),
                    userId,
                    round.getGameCode(),
                    eventBetAmount,
                    winAmount
            ));
        }
    }

    private void handleBetAndSettle(String providerCode,
                                    Long userId,
                                    String roundOrderNo,
                                    String gameCode,
                                    String currency,
                                    String rawBody,
                                    ThirdCallbackCommand cmd,
                                    LocalDateTime now) {
        BigDecimal betAmount = positiveAmount(cmd.getBetAmount() != null ? cmd.getBetAmount() : cmd.getAmount(), "下注金额必须大于 0");
        BigDecimal winAmount = positiveOrZero(cmd.getWinAmount());
        BigDecimal validBet = cmd.getValidBetAmount() != null ? positiveOrZero(cmd.getValidBetAmount()) : betAmount;

        walletMutationApi.deductForBet(userId, roundOrderNo, betAmount, validBet, "三方游戏下注:" + gameCode);
        if (winAmount.compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.creditForWin(userId, roundOrderNo, winAmount, "三方游戏派奖:" + gameCode);
        }

        GameThirdRound round = new GameThirdRound();
        round.setRoundOrderNo(roundOrderNo);
        round.setUserId(userId);
        round.setGameCode(gameCode);
        round.setProviderCode(providerCode);
        round.setBetAmount(betAmount);
        round.setWinAmount(winAmount);
        round.setValidBetAmount(validBet);
        round.setOutcome(winAmount.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE");
        round.setStatus(GameThirdRound.STATUS_SETTLED);
        round.setExternalRoundId(cmd.getExternalRoundId());
        round.setExternalTxId(cmd.getExternalTxId());
        round.setSessionId(cmd.getSessionId());
        round.setCurrency(currency);
        round.setSettleTime(now);
        round.setRawPayload(truncate(rawBody, 4000));
        round.setCreateTime(now);
        roundMapper.insert(round);

        eventPublisher.publishEvent(new BetSettledEvent(roundOrderNo, userId, gameCode, validBet));
        if (winAmount.compareTo(BigDecimal.ZERO) > 0) {
            eventPublisher.publishEvent(new GameWinSettledEvent(roundOrderNo, userId, gameCode, betAmount, winAmount));
        }
    }

    private void handleCancel(String providerCode,
                              Long userId,
                              String roundOrderNo,
                              String gameCode,
                              String currency,
                              String rawBody,
                              ThirdCallbackCommand cmd,
                              LocalDateTime now) {
        GameThirdRound round = findRound(roundOrderNo, providerCode, cmd.getExternalRoundId());
        if (round != null && Objects.equals(round.getStatus(), GameThirdRound.STATUS_CANCELLED)) {
            return;
        }
        BigDecimal refundAmount = positiveOrZero(cmd.getAmount());
        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0 && round != null) {
            refundAmount = positiveOrZero(round.getBetAmount());
        }
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.refundForCancel(userId, roundOrderNo, refundAmount, "三方游戏撤单退款:" + gameCode);
        }
        if (round != null) {
            round.setStatus(GameThirdRound.STATUS_CANCELLED);
            round.setOutcome("CANCEL");
            round.setExternalTxId(cmd.getExternalTxId());
            round.setSettleTime(now);
            round.setRawPayload(truncate(rawBody, 4000));
            roundMapper.updateById(round);
        }
    }

    private GameThirdTx findTx(String providerCode, String externalTxId) {
        return thirdTxMapper.selectOne(
                new LambdaQueryWrapper<GameThirdTx>()
                        .eq(GameThirdTx::getProviderCode, providerCode)
                        .eq(GameThirdTx::getExternalTxId, externalTxId)
        );
    }

    private GameThirdRound findRound(String roundOrderNo, String providerCode, String externalRoundId) {
        GameThirdRound round = roundMapper.selectOne(
                new LambdaQueryWrapper<GameThirdRound>()
                        .eq(GameThirdRound::getRoundOrderNo, roundOrderNo)
        );
        if (round == null && StringUtils.hasText(externalRoundId)) {
            round = roundMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdRound>()
                            .eq(GameThirdRound::getProviderCode, providerCode)
                            .eq(GameThirdRound::getExternalRoundId, externalRoundId)
                            .orderByDesc(GameThirdRound::getId)
                            .last("LIMIT 1")
            );
        }
        return round;
    }

    private BigDecimal queryBalance(Long userId) {
        Map<Long, WalletSnapshotDTO> map = walletQueryApi.batchGetWallets(List.of(userId));
        WalletSnapshotDTO wallet = map.get(userId);
        if (wallet == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        return wallet.getBalance() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : wallet.getBalance().setScale(4, RoundingMode.HALF_UP);
    }

    private String resolveRoundOrderNo(ThirdCallbackCommand cmd) {
        if (StringUtils.hasText(cmd.getRoundOrderNo())) {
            return cmd.getRoundOrderNo().trim();
        }
        if (StringUtils.hasText(cmd.getExternalRoundId())) {
            return cmd.getExternalRoundId().trim();
        }
        return cmd.getExternalTxId().trim();
    }

    private BigDecimal positiveAmount(BigDecimal val, String errMsg) {
        if (val == null || val.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, errMsg);
        }
        return val.setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal positiveOrZero(BigDecimal val) {
        if (val == null || val.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return val.setScale(4, RoundingMode.HALF_UP);
    }

    private Map<String, Object> buildSuccessResponse(String action,
                                                     Long userId,
                                                     String externalTxId,
                                                     BigDecimal balance,
                                                     String currency,
                                                     boolean idempotentHit) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", 0);
        map.put("msg", "ok");
        map.put("action", action);
        map.put("userId", userId);
        if (StringUtils.hasText(externalTxId)) {
            map.put("externalTxId", externalTxId);
        }
        map.put("balance", balance);
        map.put("currency", currency);
        map.put("idempotent", idempotentHit);
        return map;
    }

    private Map<String, Object> parseSnapshot(String json) {
        try {
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
            map.put("idempotent", true);
            return map;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "幂等快照反序列化失败");
        }
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "响应快照序列化失败");
        }
    }

    private void recordErrorLog(String providerCode,
                                String action,
                                String requestUrl,
                                String traceId,
                                Long userId,
                                String roundOrderNo,
                                int httpStatus,
                                String errorCode,
                                String errorMsg,
                                String rawBody,
                                long startNs) {
        try {
            TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
            requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            requiresNew.executeWithoutResult(status -> {
                ThirdApiErrorLog log = new ThirdApiErrorLog();
                log.setProviderCode(providerCode);
                log.setApiAction(action);
                log.setDirection("INBOUND");
                log.setRequestUrl(truncate(requestUrl, 500));
                log.setTraceId(traceId);
                log.setUserId(userId);
                log.setRoundOrderNo(truncate(roundOrderNo, 64));
                log.setHttpStatus(httpStatus);
                log.setErrorCode(truncate(errorCode, 64));
                log.setErrorMsg(truncate(errorMsg, 500));
                log.setRequestBody(truncate(rawBody, 4000));
                log.setResponseBody("");
                log.setLatencyMs((System.nanoTime() - startNs) / 1_000_000L);
                log.setAlertStatus(0);
                log.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
                errorLogMapper.insert(log);
            });
        } catch (Exception ignored) {
            // 错误日志落库失败不影响主异常返回
        }
    }

    private String truncate(String val, int maxLen) {
        if (val == null) {
            return "";
        }
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
