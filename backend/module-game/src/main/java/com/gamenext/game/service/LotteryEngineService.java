package com.gamenext.game.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.GameWinSettledEvent;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.game.dto.*;
import com.gamenext.game.engine.LotteryRoomConfig;
import com.gamenext.game.engine.LotteryRulesEngine;
import com.gamenext.game.entity.GameLotteryBet;
import com.gamenext.game.entity.GameLotteryIssue;
import com.gamenext.game.entity.GameLotteryPlayConfig;
import com.gamenext.game.entity.GameLotteryRoomConfig;
import com.gamenext.game.entity.GameLotteryWinRateConfig;
import com.gamenext.game.mapper.GameLotteryBetMapper;
import com.gamenext.game.mapper.GameLotteryIssueMapper;
import com.gamenext.game.mapper.GameLotteryPlayConfigMapper;
import com.gamenext.game.mapper.GameLotteryRoomConfigMapper;
import com.gamenext.game.mapper.GameLotteryWinRateConfigMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class LotteryEngineService {

    private static final BigDecimal DEFAULT_FEE_RATE = new BigDecimal("0.02");
    private static final BigDecimal MAX_FEE_RATE = new BigDecimal("0.5");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final SecureRandom CONTROL_RANDOM = new SecureRandom();
    private static final int MULTI_DIGIT_SAMPLE_SIZE = 30;

    private final GameLotteryIssueMapper issueMapper;
    private final GameLotteryBetMapper betMapper;
    private final GameLotteryRoomConfigMapper roomConfigMapper;
    private final GameLotteryPlayConfigMapper playConfigMapper;
    private final GameLotteryWinRateConfigMapper winRateConfigMapper;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 定时巡检前置步骤：确保所有房间当前期号存在，并将已到封盘时间的期号原子置为封盘。
     */
    public List<Long> ensureIssuesAndFindDueToDraw() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long nowEpoch = now.toEpochSecond(ZoneOffset.UTC);

        for (LotteryRoomConfig room : LotteryRoomConfig.getAllRooms()) {
            long periodIndex = nowEpoch / room.getIntervalSeconds();
            ensureIssueForSlot(room, periodIndex, now);
        }

        issueMapper.closeDueIssues(now);

        return issueMapper.selectList(
                new LambdaQueryWrapper<GameLotteryIssue>()
                        .select(GameLotteryIssue::getId)
                        .in(GameLotteryIssue::getStatus, GameLotteryIssue.STATUS_OPEN, GameLotteryIssue.STATUS_CLOSED)
                        .le(GameLotteryIssue::getDrawTime, now)
                        .orderByAsc(GameLotteryIssue::getDrawTime)
        ).stream().map(GameLotteryIssue::getId).toList();
    }

    /**
     * 原子抢占期号并逐单结算派奖（事务方法，由调度器或管理端调用）。
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean drawAndSettleIssue(Long issueId) {
        GameLotteryIssue issue = issueMapper.selectById(issueId);
        if (issue == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "彩票期号不存在");
        }
        if (Objects.equals(issue.getStatus(), GameLotteryIssue.STATUS_DRAWN)) {
            return false;
        }

        List<GameLotteryBet> pendingBets = null;
        LotteryRulesEngine.DrawOutcome outcome;
        if (StringUtils.hasText(issue.getPresetResult())) {
            outcome = LotteryRulesEngine.generateDrawOutcome(
                    issue.getGameKind(), issue.getPresetResult(), objectMapper
            );
        } else {
            pendingBets = loadPendingBets(issue);
            outcome = generateControlledOrRandomOutcome(issue, pendingBets);
        }

        int claimed = issueMapper.claimForDraw(issueId, outcome.drawResult(), outcome.drawDetailJson());
        if (claimed != 1) {
            return false;
        }

        if (pendingBets == null) {
            pendingBets = loadPendingBets(issue);
        }
        LocalDateTime settleTime = LocalDateTime.now(ZoneOffset.UTC);

        for (GameLotteryBet bet : pendingBets) {
            BigDecimal effectiveOdds = resolveEffectiveOdds(
                    bet.getGameKind(), bet.getPlayCode(), bet.getBetContent(), outcome.drawResult()
            );
            boolean win = effectiveOdds.compareTo(BigDecimal.ZERO) > 0;
            BigDecimal winAmount = win
                    ? bet.getRealBetAmount().multiply(effectiveOdds).setScale(4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            int targetStatus = win ? GameLotteryBet.STATUS_WIN : GameLotteryBet.STATUS_LOSE;

            int settled = betMapper.settleIfPending(bet.getId(), targetStatus, effectiveOdds, winAmount, settleTime);
            if (settled == 1) {
                if (win && winAmount.compareTo(BigDecimal.ZERO) > 0) {
                    walletMutationApi.creditForWin(
                            bet.getUserId(),
                            bet.getOrderNo(),
                            winAmount,
                            "彩票中奖派奖:" + bet.getGameKind() + "/" + bet.getIssueNo()
                    );
                    eventPublisher.publishEvent(new GameWinSettledEvent(
                            bet.getOrderNo(),
                            bet.getUserId(),
                            bet.getGameKind(),
                            bet.getRealBetAmount(),
                            winAmount
                    ));
                }
                eventPublisher.publishEvent(new BetSettledEvent(
                        bet.getOrderNo(),
                        bet.getUserId(),
                        bet.getGameKind(),
                        bet.getRealBetAmount()
                ));
            }
        }
        return true;
    }

    /**
     * H5 获取当前期号、倒计时、封盘状态及近 10 期开奖记录。
     */
    public LotteryCurrentVO getCurrentInfo(String roomCode) {
        LotteryRoomConfig room = LotteryRoomConfig.getRequiredRoom(roomCode);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long nowEpoch = now.toEpochSecond(ZoneOffset.UTC);
        long periodIndex = nowEpoch / room.getIntervalSeconds();

        GameLotteryIssue issue = ensureIssueForSlot(room, periodIndex, now);
        if (Objects.equals(issue.getStatus(), GameLotteryIssue.STATUS_DRAWN)) {
            // 若当前时间槽已由运营提前人工开奖，自动预开下一周期
            issue = ensureIssueForSlot(room, periodIndex + 1, now);
        }

        long countdown = Math.max(0, Duration.between(now, issue.getDrawTime()).getSeconds());
        long closeCountdown = Math.max(0, Duration.between(now, issue.getCloseTime()).getSeconds());

        List<LotteryIssueVO> history = issueMapper.selectList(
                new LambdaQueryWrapper<GameLotteryIssue>()
                        .eq(GameLotteryIssue::getRoomCode, room.getRoomCode())
                        .eq(GameLotteryIssue::getStatus, GameLotteryIssue.STATUS_DRAWN)
                        .orderByDesc(GameLotteryIssue::getId)
                        .last("LIMIT 10")
        ).stream().map(this::toIssueVO).toList();

        LotteryCurrentVO vo = new LotteryCurrentVO();
        vo.setIssueId(issue.getId());
        vo.setGameKind(issue.getGameKind());
        vo.setRoomCode(issue.getRoomCode());
        vo.setIssueNo(issue.getIssueNo());
        vo.setStatus(issue.getStatus());
        vo.setClosed(!Objects.equals(issue.getStatus(), GameLotteryIssue.STATUS_OPEN) || closeCountdown <= 0);
        vo.setCountdownSeconds(countdown);
        vo.setCloseCountdownSeconds(closeCountdown);
        vo.setOpenTime(issue.getOpenTime());
        vo.setCloseTime(issue.getCloseTime());
        vo.setDrawTime(issue.getDrawTime());
        vo.setHistory(history);
        return vo;
    }

    /**
     * H5 开奖走势分页。
     */
    public PageResult<LotteryIssueVO> pageHistory(LotteryHistoryQuery query) {
        LotteryRoomConfig room = LotteryRoomConfig.getRequiredRoom(query.getRoomCode());
        Page<GameLotteryIssue> page = issueMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<GameLotteryIssue>()
                        .eq(GameLotteryIssue::getRoomCode, room.getRoomCode())
                        .eq(GameLotteryIssue::getStatus, GameLotteryIssue.STATUS_DRAWN)
                        .orderByDesc(GameLotteryIssue::getId)
        );
        return PageResult.of(
                page.getRecords().stream().map(this::toIssueVO).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize()
        );
    }

    /**
     * H5 彩票下单（校验封盘、动态抽水、同事务扣款与写注单）。
     */
    @Transactional(rollbackFor = Exception.class)
    public LotteryBetVO placeBet(LotteryBetReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.getRequiredActiveMember(userId);
        memberQueryApi.checkNotBlacklisted(userId, "BETTING", "您已被限制投注，请联系客服");
        memberQueryApi.checkBetAllowed(userId);

        String roomCode = req.getRoomCode().trim();
        String issueNo = req.getIssueNo().trim();
        String playCode = req.getPlayCode().trim().toUpperCase();
        String betContent = req.getBetContent().trim().toUpperCase();

        LotteryRoomConfig room = LotteryRoomConfig.getRequiredRoom(roomCode);
        GameLotteryRoomConfig roomConfig = roomConfigMapper.selectOne(
                new LambdaQueryWrapper<GameLotteryRoomConfig>()
                        .eq(GameLotteryRoomConfig::getRoomCode, roomCode)
        );
        if (roomConfig != null && !Objects.equals(roomConfig.getStatus(), GameLotteryRoomConfig.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该彩票房间暂未开放");
        }

        LotteryRulesEngine.validateBet(room.getGameKind(), playCode, betContent);

        BigDecimal betAmount = req.getBetAmount().setScale(4, RoundingMode.HALF_UP);
        GameLotteryPlayConfig playConfig = resolvePlayConfig(room.getGameKind(), playCode, betContent);
        if (playConfig != null) {
            if (!Objects.equals(playConfig.getStatus(), GameLotteryPlayConfig.STATUS_ENABLED)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "该玩法暂未开放");
            }
            if (playConfig.getMinBet() != null && betAmount.compareTo(playConfig.getMinBet()) < 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "单注金额不能小于最小限红 " + playConfig.getMinBet().stripTrailingZeros().toPlainString());
            }
            if (playConfig.getMaxBet() != null && betAmount.compareTo(playConfig.getMaxBet()) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "单注金额不能大于最大限红 " + playConfig.getMaxBet().stripTrailingZeros().toPlainString());
            }
        }

        GameLotteryIssue issue = issueMapper.selectOne(
                new LambdaQueryWrapper<GameLotteryIssue>()
                        .eq(GameLotteryIssue::getRoomCode, roomCode)
                        .eq(GameLotteryIssue::getIssueNo, issueNo)
        );
        if (issue == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "期号不存在");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (!Objects.equals(issue.getStatus(), GameLotteryIssue.STATUS_OPEN) || !now.isBefore(issue.getCloseTime())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前期号已封盘");
        }

        BigDecimal feeRate = getLotteryFeeRate();
        BigDecimal feeAmount = betAmount.multiply(feeRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal realBetAmount = betAmount.subtract(feeAmount);
        String orderNo = nextOrderNo("BET");

        walletMutationApi.deductForBet(
                userId,
                orderNo,
                betAmount,
                realBetAmount,
                "彩票下注:" + room.getGameKind() + "/" + issueNo
        );

        // 在钱包行锁串行化后以当前读校验单期累计限红，超限则抛异常回滚扣款事务
        if (playConfig != null && playConfig.getPeriodMaxBet() != null) {
            BigDecimal alreadyBet = betMapper.selectPeriodBetAmountsForUpdate(userId, roomCode, issueNo, playCode)
                    .stream()
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (alreadyBet.add(betAmount).compareTo(playConfig.getPeriodMaxBet()) > 0) {
                throw new BizException(ErrorCode.BIZ_ERROR,
                        "本期该玩法累计下注金额超过单期限红 " + playConfig.getPeriodMaxBet().stripTrailingZeros().toPlainString());
            }
        }

        GameLotteryBet bet = new GameLotteryBet();
        bet.setOrderNo(orderNo);
        bet.setUserId(userId);
        bet.setGameKind(room.getGameKind());
        bet.setRoomCode(roomCode);
        bet.setIssueNo(issueNo);
        bet.setPlayCode(playCode);
        bet.setBetContent(betContent);
        bet.setBetAmount(betAmount);
        bet.setFeeAmount(feeAmount);
        bet.setRealBetAmount(realBetAmount);
        bet.setOdds(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        bet.setWinAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        bet.setStatus(GameLotteryBet.STATUS_PENDING);
        bet.setCreateTime(now);
        betMapper.insert(bet);

        // 二次核验期号状态，防止封盘/开奖临界点并发窗口导致注单漏结算
        GameLotteryIssue latestIssue = issueMapper.selectById(issue.getId());
        if (latestIssue == null || !Objects.equals(latestIssue.getStatus(), GameLotteryIssue.STATUS_OPEN)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前期号已封盘");
        }

        return toBetVO(bet, null);
    }

    /**
     * H5 长龙助手：统计各彩种最近已开奖期号的连续同属性连出期数（>=2）。
     */
    public List<LongDragonVO> listLongDragon() {
        List<LongDragonVO> result = new ArrayList<>();
        Map<String, BigDecimal> oddsCache = new HashMap<>();

        List<GameLotteryRoomConfig> enabledRooms = roomConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryRoomConfig>()
                        .eq(GameLotteryRoomConfig::getStatus, GameLotteryRoomConfig.STATUS_ENABLED)
                        .orderByAsc(GameLotteryRoomConfig::getSortOrder)
        );
        List<String> roomCodes = enabledRooms.isEmpty()
                ? LotteryRoomConfig.getAllRooms().stream().map(LotteryRoomConfig::getRoomCode).toList()
                : enabledRooms.stream().map(GameLotteryRoomConfig::getRoomCode).toList();

        for (String roomCode : roomCodes) {
            LotteryRoomConfig room = LotteryRoomConfig.getRequiredRoom(roomCode);
            List<GameLotteryIssue> drawnIssues = issueMapper.selectList(
                    new LambdaQueryWrapper<GameLotteryIssue>()
                            .eq(GameLotteryIssue::getRoomCode, roomCode)
                            .eq(GameLotteryIssue::getStatus, GameLotteryIssue.STATUS_DRAWN)
                            .orderByDesc(GameLotteryIssue::getId)
                            .last("LIMIT 30")
            );
            if (drawnIssues.size() < 2) {
                continue;
            }
            collectLongDragonsForRoom(room, drawnIssues, result, oddsCache);
        }

        result.sort(Comparator.comparingInt(LongDragonVO::getStreakCount).reversed());
        return result;
    }

    private void collectLongDragonsForRoom(
            LotteryRoomConfig room,
            List<GameLotteryIssue> issues,
            List<LongDragonVO> result,
            Map<String, BigDecimal> oddsCache) {
        String kind = room.getGameKind();
        String gameName = resolveGameName(kind);
        String latestIssueNo = issues.get(0).getIssueNo();

        switch (kind) {
            case LotteryRoomConfig.KIND_WINGO, LotteryRoomConfig.KIND_TRX_WINGO -> {
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "BIG_SMALL", latestIssueNo,
                        issues, i -> extractWinGoAttr(i.getDrawResult(), true), oddsCache);
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "COLOR", latestIssueNo,
                        issues, i -> extractWinGoAttr(i.getDrawResult(), false), oddsCache);
            }
            case LotteryRoomConfig.KIND_FIVE_D -> {
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "SUM", latestIssueNo,
                        issues, i -> extractSumAttr(i.getDrawResult(), 5, 0, 9, 23, true), oddsCache);
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "SUM", latestIssueNo,
                        issues, i -> extractSumAttr(i.getDrawResult(), 5, 0, 9, 23, false), oddsCache);
            }
            case LotteryRoomConfig.KIND_K3 -> {
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "SUM", latestIssueNo,
                        issues, i -> extractSumAttr(i.getDrawResult(), 3, 1, 6, 11, true), oddsCache);
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "SUM", latestIssueNo,
                        issues, i -> extractSumAttr(i.getDrawResult(), 3, 1, 6, 11, false), oddsCache);
            }
            case LotteryRoomConfig.KIND_DRAGON_TIGER ->
                addStreakIfQualified(result, kind, gameName, room.getRoomCode(), "SIDE", latestIssueNo,
                        issues, i -> extractDragonTigerSide(i.getDrawResult()), oddsCache);
            default -> {
            }
        }
    }

    private void addStreakIfQualified(
            List<LongDragonVO> result,
            String gameCode,
            String gameName,
            String roomCode,
            String playType,
            String latestIssueNo,
            List<GameLotteryIssue> issues,
            java.util.function.Function<GameLotteryIssue, String> attrExtractor,
            Map<String, BigDecimal> oddsCache) {
        String firstAttr = attrExtractor.apply(issues.get(0));
        if (!StringUtils.hasText(firstAttr)) {
            return;
        }
        int streak = 1;
        for (int i = 1; i < issues.size(); i++) {
            String attr = attrExtractor.apply(issues.get(i));
            if (firstAttr.equals(attr)) {
                streak++;
            } else {
                break;
            }
        }
        if (streak >= 2) {
            String cacheKey = gameCode + "|" + playType + "|" + firstAttr;
            BigDecimal odds = oddsCache.computeIfAbsent(cacheKey, k -> {
                GameLotteryPlayConfig cfg = resolvePlayConfig(gameCode, playType, firstAttr);
                if (cfg != null && cfg.getOdds() != null) {
                    return cfg.getOdds().setScale(4, RoundingMode.HALF_UP);
                }
                return LotteryRoomConfig.KIND_DRAGON_TIGER.equals(gameCode)
                        ? new BigDecimal("1.9500")
                        : new BigDecimal("2.0000");
            });
            result.add(new LongDragonVO(gameCode, gameName, roomCode, playType, firstAttr, streak, latestIssueNo, odds));
        }
    }

    private String resolveGameName(String gameKind) {
        return switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO -> "WinGo";
            case LotteryRoomConfig.KIND_TRX_WINGO -> "TrxWinGo";
            case LotteryRoomConfig.KIND_FIVE_D -> "5D";
            case LotteryRoomConfig.KIND_K3 -> "K3";
            case LotteryRoomConfig.KIND_DRAGON_TIGER -> "龙虎斗";
            default -> gameKind;
        };
    }

    private String extractWinGoAttr(String drawResult, boolean bigSmall) {
        if (!StringUtils.hasText(drawResult)) {
            return null;
        }
        try {
            int num = Integer.parseInt(drawResult.trim());
            if (bigSmall) {
                return num >= 5 ? "BIG" : "SMALL";
            }
            return num % 2 == 1 ? "GREEN" : "RED";
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String extractSumAttr(String drawResult, int count, int min, int max, int bigThreshold, boolean bigSmall) {
        if (!StringUtils.hasText(drawResult)) {
            return null;
        }
        try {
            String[] parts = drawResult.trim().split(",");
            if (parts.length != count) {
                return null;
            }
            int sum = 0;
            for (String p : parts) {
                int v = Integer.parseInt(p.trim());
                if (v < min || v > max) {
                    return null;
                }
                sum += v;
            }
            if (bigSmall) {
                return sum >= bigThreshold ? "BIG" : "SMALL";
            }
            return sum % 2 == 1 ? "ODD" : "EVEN";
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private String extractDragonTigerSide(String drawResult) {
        if (!StringUtils.hasText(drawResult)) {
            return null;
        }
        try {
            int[] dt = LotteryRulesEngine.parseDragonTigerPoints(drawResult);
            String winner = LotteryRulesEngine.resolveDragonTigerWinner(dt[0], dt[1]);
            return "TIE".equals(winner) ? null : winner;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * H5 我的注单分页。
     */
    public PageResult<LotteryBetVO> pageMyBets(LotteryMyBetsQuery query) {
        Long userId = SecurityUtils.getCurrentUserId();
        Page<GameLotteryBet> page = betMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<GameLotteryBet>()
                        .eq(GameLotteryBet::getUserId, userId)
                        .eq(StringUtils.hasText(query.getGameKind()), GameLotteryBet::getGameKind,
                                query.getGameKind() == null ? null : query.getGameKind().trim().toUpperCase())
                        .orderByDesc(GameLotteryBet::getId)
        );
        return PageResult.of(
                page.getRecords().stream().map(b -> toBetVO(b, null)).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize()
        );
    }

    /**
     * Admin 分页查询彩票期号。
     */
    public PageResult<LotteryIssueVO> pageAdminIssues(AdminIssuePageQuery query) {
        Page<GameLotteryIssue> page = issueMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<GameLotteryIssue>()
                        .eq(StringUtils.hasText(query.getGameKind()), GameLotteryIssue::getGameKind,
                                query.getGameKind() == null ? null : query.getGameKind().trim().toUpperCase())
                        .eq(StringUtils.hasText(query.getRoomCode()), GameLotteryIssue::getRoomCode,
                                query.getRoomCode() == null ? null : query.getRoomCode().trim())
                        .eq(query.getStatus() != null, GameLotteryIssue::getStatus, query.getStatus())
                        .orderByDesc(GameLotteryIssue::getId)
        );
        return PageResult.of(
                page.getRecords().stream().map(this::toIssueVO).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize()
        );
    }

    /**
     * Admin 设置预设开奖号。
     */
    @Transactional(rollbackFor = Exception.class)
    public void presetIssue(Long id, AdminPresetIssueReq req) {
        GameLotteryIssue issue = issueMapper.selectById(id);
        if (issue == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "彩票期号不存在");
        }
        if (Objects.equals(issue.getStatus(), GameLotteryIssue.STATUS_DRAWN)) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该期号已开奖，无法设置预设");
        }
        String normalized = LotteryRulesEngine.normalizePresetResult(issue.getGameKind(), req.getPresetResult());
        issue.setPresetResult(normalized);
        issueMapper.updateById(issue);
    }

    /**
     * Admin 人工立即开奖结算。
     */
    @Transactional(rollbackFor = Exception.class)
    public void drawNow(Long id) {
        boolean drawn = drawAndSettleIssue(id);
        if (!drawn) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该期号已开奖，请勿重复操作");
        }
    }

    /**
     * Admin 统一注单分页查询。
     */
    public PageResult<LotteryBetVO> pageAdminBets(AdminBetPageQuery query) {
        List<Long> matchedUserIds = null;
        if (StringUtils.hasText(query.getMemberAccount())) {
            matchedUserIds = memberQueryApi.findUserIdsByAccountLike(query.getMemberAccount());
            if (matchedUserIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0, query.getPageNo(), query.getPageSize());
            }
        }

        Page<GameLotteryBet> page = betMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<GameLotteryBet>()
                        .eq(StringUtils.hasText(query.getGameKind()), GameLotteryBet::getGameKind,
                                query.getGameKind() == null ? null : query.getGameKind().trim().toUpperCase())
                        .in(matchedUserIds != null, GameLotteryBet::getUserId, matchedUserIds)
                        .eq(StringUtils.hasText(query.getIssueNo()), GameLotteryBet::getIssueNo,
                                query.getIssueNo() == null ? null : query.getIssueNo().trim())
                        .orderByDesc(GameLotteryBet::getId)
        );
        List<GameLotteryBet> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(
                records.stream().map(GameLotteryBet::getUserId).toList()
        );
        List<LotteryBetVO> vos = records.stream().map(b -> {
            MemberBriefDTO m = memberMap.get(b.getUserId());
            return toBetVO(b, m != null ? m.getAccount() : null);
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public void exportAdminBetsCsv(AdminBetPageQuery query, HttpServletResponse response) throws IOException {
        List<Long> matchedUserIds;
        if (StringUtils.hasText(query.getMemberAccount())) {
            matchedUserIds = memberQueryApi.findUserIdsByAccountLike(query.getMemberAccount());
        } else {
            matchedUserIds = null;
        }
        String gameKind = StringUtils.hasText(query.getGameKind()) ? query.getGameKind().trim().toUpperCase() : null;
        String issueNo = StringUtils.hasText(query.getIssueNo()) ? query.getIssueNo().trim() : null;
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));
        Map<Long, String> accountCache = new HashMap<>();

        List<String> headers = List.of("注单号", "会员ID", "会员账号", "彩种", "房间", "期号", "玩法", "投注内容", "投注金额", "手续费", "有效投注", "赔率", "中奖金额", "状态", "下注时间", "结算时间");
        CsvExportHelper.writeBatchedCsv(
                response,
                "lottery_bets.csv",
                headers,
                pageNo -> {
                    if (matchedUserIds != null && matchedUserIds.isEmpty()) {
                        return Collections.emptyList();
                    }
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    List<GameLotteryBet> batch = betMapper.selectList(
                            new LambdaQueryWrapper<GameLotteryBet>()
                                    .eq(gameKind != null, GameLotteryBet::getGameKind, gameKind)
                                    .in(matchedUserIds != null, GameLotteryBet::getUserId, matchedUserIds)
                                    .eq(issueNo != null, GameLotteryBet::getIssueNo, issueNo)
                                    .orderByDesc(GameLotteryBet::getId)
                                    .last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset)
                    );
                    if (!batch.isEmpty()) {
                        Set<Long> missing = batch.stream().map(GameLotteryBet::getUserId)
                                .filter(uid -> uid != null && !accountCache.containsKey(uid))
                                .collect(java.util.stream.Collectors.toSet());
                        if (!missing.isEmpty()) {
                            memberQueryApi.batchGetMembers(missing)
                                    .forEach((uid, m) -> accountCache.put(uid, m.getAccount()));
                        }
                    }
                    return batch;
                },
                b -> List.of(
                        b.getOrderNo(),
                        b.getUserId(),
                        accountCache.getOrDefault(b.getUserId(), ""),
                        b.getGameKind(),
                        b.getRoomCode(),
                        b.getIssueNo(),
                        b.getPlayCode(),
                        b.getBetContent(),
                        b.getBetAmount() == null ? "0" : b.getBetAmount().toPlainString(),
                        b.getFeeAmount() == null ? "0" : b.getFeeAmount().toPlainString(),
                        b.getRealBetAmount() == null ? "0" : b.getRealBetAmount().toPlainString(),
                        b.getOdds() == null ? "0" : b.getOdds().toPlainString(),
                        b.getWinAmount() == null ? "0" : b.getWinAmount().toPlainString(),
                        switch (b.getStatus() == null ? -1 : b.getStatus()) {
                            case GameLotteryBet.STATUS_PENDING -> "待开奖";
                            case GameLotteryBet.STATUS_WIN -> "已中奖";
                            case GameLotteryBet.STATUS_LOSE -> "未中奖";
                            default -> String.valueOf(b.getStatus());
                        },
                        CsvExportHelper.formatTime(b.getCreateTime(), siteZone),
                        CsvExportHelper.formatTime(b.getSettleTime(), siteZone)
                )
        );
    }

    private List<GameLotteryBet> loadPendingBets(GameLotteryIssue issue) {
        return betMapper.selectList(
                new LambdaQueryWrapper<GameLotteryBet>()
                        .eq(GameLotteryBet::getRoomCode, issue.getRoomCode())
                        .eq(GameLotteryBet::getIssueNo, issue.getIssueNo())
                        .eq(GameLotteryBet::getStatus, GameLotteryBet.STATUS_PENDING)
                        .orderByAsc(GameLotteryBet::getId)
        );
    }

    private LotteryRulesEngine.DrawOutcome generateControlledOrRandomOutcome(
            GameLotteryIssue issue, List<GameLotteryBet> pendingBets) {
        GameLotteryWinRateConfig config = winRateConfigMapper.selectOne(
                new LambdaQueryWrapper<GameLotteryWinRateConfig>()
                        .eq(GameLotteryWinRateConfig::getGameKind, issue.getGameKind())
        );
        if (config == null
                || !Objects.equals(config.getStatus(), GameLotteryWinRateConfig.STATUS_ENABLED)
                || GameLotteryWinRateConfig.MODE_RANDOM.equalsIgnoreCase(config.getControlMode())
                || pendingBets.isEmpty()) {
            return LotteryRulesEngine.generateDrawOutcome(issue.getGameKind(), null, objectMapper);
        }

        BigDecimal totalValidBet = pendingBets.stream()
                .map(GameLotteryBet::getRealBetAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal minPoolBet = config.getMinPoolBet() != null ? config.getMinPoolBet() : BigDecimal.ZERO;
        if (totalValidBet.compareTo(minPoolBet) < 0) {
            return LotteryRulesEngine.generateDrawOutcome(issue.getGameKind(), null, objectMapper);
        }

        List<String> candidates = buildControlCandidates(issue.getGameKind());
        if (candidates.isEmpty()) {
            return LotteryRulesEngine.generateDrawOutcome(issue.getGameKind(), null, objectMapper);
        }

        String mode = config.getControlMode().trim().toUpperCase();
        if (!GameLotteryWinRateConfig.MODE_KILL_PROFIT.equals(mode)
                && !GameLotteryWinRateConfig.MODE_TARGET_RATE.equals(mode)) {
            return LotteryRulesEngine.generateDrawOutcome(issue.getGameKind(), null, objectMapper);
        }

        BigDecimal targetKillRate = config.getTargetKillRate() != null ? config.getTargetKillRate() : BigDecimal.ZERO;
        BigDecimal targetPayout = totalValidBet
                .multiply(BigDecimal.ONE.subtract(targetKillRate))
                .setScale(4, RoundingMode.HALF_UP);

        Map<String, Optional<GameLotteryPlayConfig>> playConfigCache = new HashMap<>();
        BigDecimal bestScore = null;
        List<String> bestCandidates = new ArrayList<>();

        for (String candidate : candidates) {
            BigDecimal totalPayout = BigDecimal.ZERO;
            for (GameLotteryBet bet : pendingBets) {
                BigDecimal odds = resolveEffectiveOddsCached(
                        bet.getGameKind(), bet.getPlayCode(), bet.getBetContent(), candidate, playConfigCache
                );
                if (odds.compareTo(BigDecimal.ZERO) > 0) {
                    totalPayout = totalPayout.add(
                            bet.getRealBetAmount().multiply(odds).setScale(4, RoundingMode.HALF_UP)
                    );
                }
            }
            BigDecimal score = GameLotteryWinRateConfig.MODE_KILL_PROFIT.equals(mode)
                    ? totalPayout
                    : totalPayout.subtract(targetPayout).abs();
            if (bestScore == null || score.compareTo(bestScore) < 0) {
                bestScore = score;
                bestCandidates.clear();
                bestCandidates.add(candidate);
            } else if (score.compareTo(bestScore) == 0) {
                bestCandidates.add(candidate);
            }
        }

        String chosen = bestCandidates.get(CONTROL_RANDOM.nextInt(bestCandidates.size()));
        return LotteryRulesEngine.generateDrawOutcome(issue.getGameKind(), chosen, objectMapper);
    }

    private List<String> buildControlCandidates(String gameKind) {
        return switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO, LotteryRoomConfig.KIND_TRX_WINGO -> {
                List<String> list = new ArrayList<>(10);
                for (int i = 0; i <= 9; i++) {
                    list.add(String.valueOf(i));
                }
                yield list;
            }
            case LotteryRoomConfig.KIND_FIVE_D -> {
                List<String> list = new ArrayList<>(MULTI_DIGIT_SAMPLE_SIZE);
                for (int s = 0; s < MULTI_DIGIT_SAMPLE_SIZE; s++) {
                    list.add(randomDigitsString(5, 0, 9));
                }
                yield list;
            }
            case LotteryRoomConfig.KIND_K3 -> {
                List<String> list = new ArrayList<>(MULTI_DIGIT_SAMPLE_SIZE);
                for (int s = 0; s < MULTI_DIGIT_SAMPLE_SIZE; s++) {
                    list.add(randomDigitsString(3, 1, 6));
                }
                yield list;
            }
            case LotteryRoomConfig.KIND_DRAGON_TIGER -> List.of("龙10:虎3", "龙3:虎10", "龙7:虎7");
            default -> Collections.emptyList();
        };
    }

    private String randomDigitsString(int count, int min, int max) {
        StringBuilder sb = new StringBuilder();
        int bound = max - min + 1;
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(CONTROL_RANDOM.nextInt(bound) + min);
        }
        return sb.toString();
    }

    private BigDecimal resolveEffectiveOddsCached(
            String gameKind, String playCode, String betContent, String drawResult,
            Map<String, Optional<GameLotteryPlayConfig>> cache) {
        BigDecimal engineOdds = LotteryRulesEngine.evaluateOdds(gameKind, playCode, betContent, drawResult);
        if (engineOdds.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        String cacheKey = gameKind + "|" + playCode + "|" + betContent;
        GameLotteryPlayConfig playConfig = cache.computeIfAbsent(
                cacheKey, k -> Optional.ofNullable(resolvePlayConfig(gameKind, playCode, betContent))
        ).orElse(null);
        if (playConfig == null || playConfig.getOdds() == null || playConfig.getOdds().compareTo(BigDecimal.ONE) <= 0) {
            return engineOdds;
        }
        if ((LotteryRoomConfig.KIND_WINGO.equals(gameKind) || LotteryRoomConfig.KIND_TRX_WINGO.equals(gameKind))
                && "COLOR".equalsIgnoreCase(playCode)
                && engineOdds.compareTo(new BigDecimal("1.5000")) == 0) {
            return playConfig.getOdds().multiply(new BigDecimal("0.75")).setScale(4, RoundingMode.HALF_UP);
        }
        return playConfig.getOdds().setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal resolveEffectiveOdds(String gameKind, String playCode, String betContent, String drawResult) {
        BigDecimal engineOdds = LotteryRulesEngine.evaluateOdds(gameKind, playCode, betContent, drawResult);
        if (engineOdds.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        GameLotteryPlayConfig playConfig = resolvePlayConfig(gameKind, playCode, betContent);
        if (playConfig == null || playConfig.getOdds() == null || playConfig.getOdds().compareTo(BigDecimal.ONE) <= 0) {
            return engineOdds;
        }
        // WinGo / TrxWinGo COLOR 半赔场景（如 GREEN 开 5 或 RED 开 0，默认 1.5x），按配置赔率 0.75 倍折算
        if ((LotteryRoomConfig.KIND_WINGO.equals(gameKind) || LotteryRoomConfig.KIND_TRX_WINGO.equals(gameKind))
                && "COLOR".equalsIgnoreCase(playCode)
                && engineOdds.compareTo(new BigDecimal("1.5000")) == 0) {
            return playConfig.getOdds().multiply(new BigDecimal("0.75")).setScale(4, RoundingMode.HALF_UP);
        }
        return playConfig.getOdds().setScale(4, RoundingMode.HALF_UP);
    }

    private GameLotteryPlayConfig resolvePlayConfig(String gameKind, String playCode, String betContent) {
        if (!StringUtils.hasText(gameKind) || !StringUtils.hasText(playCode) || !StringUtils.hasText(betContent)) {
            return null;
        }
        String kind = gameKind.trim().toUpperCase();
        String play = normalizePlayCode(kind, playCode.trim().toUpperCase());
        String content = betContent.trim().toUpperCase();

        // 1. 先尝试精确匹配 (gameKind, playCode, betContent)
        GameLotteryPlayConfig exact = findPlayConfig(kind, play, content);
        if (exact != null) {
            return exact;
        }
        // 2. 再按玩法分组匹配通配 bet_option
        String mappedOption = mapBetOption(kind, play, content);
        if (mappedOption != null && !mappedOption.equals(content)) {
            return findPlayConfig(kind, play, mappedOption);
        }
        return null;
    }

    private GameLotteryPlayConfig findPlayConfig(String gameKind, String playCode, String betOption) {
        return playConfigMapper.selectOne(
                new LambdaQueryWrapper<GameLotteryPlayConfig>()
                        .eq(GameLotteryPlayConfig::getGameKind, gameKind)
                        .eq(GameLotteryPlayConfig::getPlayCode, playCode)
                        .eq(GameLotteryPlayConfig::getBetOption, betOption)
        );
    }

    private String normalizePlayCode(String gameKind, String playCode) {
        if (LotteryRoomConfig.KIND_FIVE_D.equals(gameKind) && Set.of("A", "B", "C", "D", "E").contains(playCode)) {
            return "POS_" + playCode;
        }
        return playCode;
    }

    private String mapBetOption(String gameKind, String playCode, String betContent) {
        return switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO, LotteryRoomConfig.KIND_TRX_WINGO -> switch (playCode) {
                case "COLOR" -> ("GREEN".equals(betContent) || "RED".equals(betContent)) ? "GREEN_RED" : betContent;
                case "BIG_SMALL" -> "BIG_SMALL";
                case "NUMBER" -> "0-9";
                default -> null;
            };
            case LotteryRoomConfig.KIND_FIVE_D -> {
                if ("SUM".equals(playCode)) {
                    yield "BIG_SMALL_ODD_EVEN";
                }
                if (Set.of("POS_A", "POS_B", "POS_C", "POS_D", "POS_E").contains(playCode)) {
                    yield Set.of("BIG", "SMALL", "ODD", "EVEN").contains(betContent) ? "BIG_SMALL_ODD_EVEN" : "0-9";
                }
                yield null;
            }
            case LotteryRoomConfig.KIND_K3 -> switch (playCode) {
                case "SUM" -> {
                    if (Set.of("BIG", "SMALL", "ODD", "EVEN").contains(betContent)) {
                        yield "BIG_SMALL_ODD_EVEN";
                    }
                    if ("3".equals(betContent) || "18".equals(betContent)) {
                        yield "3_18";
                    }
                    yield null;
                }
                case "TWO_DIFF" -> "TWO_DIFF";
                case "TWO_SAME" -> {
                    int tokenCount = betContent.contains(",") ? betContent.split(",").length : betContent.length();
                    yield tokenCount == 3 ? "TWO_SAME_SINGLE" : "TWO_SAME_MULTI";
                }
                case "THREE_SAME" -> "ANY".equals(betContent) ? "ANY" : "THREE_SAME_SINGLE";
                case "THREE_DIFF" -> "THREE_DIFF";
                case "THREE_CONSEC" -> "ANY";
                default -> null;
            };
            default -> null;
        };
    }

    private BigDecimal getLotteryFeeRate() {
        BigDecimal rate = sysConfigQueryApi.getDecimal("lottery_fee_rate", DEFAULT_FEE_RATE);
        if (rate == null || rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(MAX_FEE_RATE) >= 0) {
            return DEFAULT_FEE_RATE;
        }
        return rate;
    }

    private GameLotteryIssue ensureIssueForSlot(LotteryRoomConfig room, long periodIndex, LocalDateTime now) {
        int closeBeforeSeconds = 5;
        GameLotteryRoomConfig roomConfig = roomConfigMapper.selectOne(
                new LambdaQueryWrapper<GameLotteryRoomConfig>()
                        .eq(GameLotteryRoomConfig::getRoomCode, room.getRoomCode())
        );
        if (roomConfig != null && roomConfig.getCloseBeforeSeconds() != null
                && roomConfig.getCloseBeforeSeconds() > 0
                && roomConfig.getCloseBeforeSeconds() < room.getIntervalSeconds()) {
            closeBeforeSeconds = roomConfig.getCloseBeforeSeconds();
        }

        long openEpoch = periodIndex * room.getIntervalSeconds();
        long drawEpoch = (periodIndex + 1) * room.getIntervalSeconds();
        LocalDateTime openTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(openEpoch), ZoneOffset.UTC);
        LocalDateTime drawTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(drawEpoch), ZoneOffset.UTC);
        LocalDateTime closeTime = drawTime.minusSeconds(closeBeforeSeconds);

        long dayStartEpoch = openTime.toLocalDate().atStartOfDay().toEpochSecond(ZoneOffset.UTC);
        long seq = ((openEpoch - dayStartEpoch) / room.getIntervalSeconds()) + 1;
        String issueNo = openTime.format(DAY_FMT) + room.getRoomCode() + String.format("%04d", seq);

        GameLotteryIssue existing = issueMapper.selectOne(
                new LambdaQueryWrapper<GameLotteryIssue>()
                        .eq(GameLotteryIssue::getRoomCode, room.getRoomCode())
                        .eq(GameLotteryIssue::getIssueNo, issueNo)
        );
        if (existing != null) {
            return existing;
        }

        GameLotteryIssue created = new GameLotteryIssue();
        created.setGameKind(room.getGameKind());
        created.setRoomCode(room.getRoomCode());
        created.setIssueNo(issueNo);
        created.setStatus(now.isBefore(closeTime) ? GameLotteryIssue.STATUS_OPEN : GameLotteryIssue.STATUS_CLOSED);
        created.setDrawDetailJson("");
        created.setOpenTime(openTime);
        created.setCloseTime(closeTime);
        created.setDrawTime(drawTime);
        try {
            issueMapper.insert(created);
            return created;
        } catch (DuplicateKeyException ex) {
            return issueMapper.selectOne(
                    new LambdaQueryWrapper<GameLotteryIssue>()
                            .eq(GameLotteryIssue::getRoomCode, room.getRoomCode())
                            .eq(GameLotteryIssue::getIssueNo, issueNo)
            );
        }
    }

    private LotteryIssueVO toIssueVO(GameLotteryIssue issue) {
        LotteryIssueVO vo = new LotteryIssueVO();
        vo.setId(issue.getId());
        vo.setGameKind(issue.getGameKind());
        vo.setRoomCode(issue.getRoomCode());
        vo.setIssueNo(issue.getIssueNo());
        vo.setStatus(issue.getStatus());
        vo.setPresetResult(issue.getPresetResult());
        vo.setDrawResult(issue.getDrawResult());
        vo.setDrawDetailJson(issue.getDrawDetailJson());
        vo.setOpenTime(issue.getOpenTime());
        vo.setCloseTime(issue.getCloseTime());
        vo.setDrawTime(issue.getDrawTime());
        if (LotteryRoomConfig.KIND_TRX_WINGO.equalsIgnoreCase(issue.getGameKind())) {
            populateTrxBlockInfo(issue, vo);
        }
        return vo;
    }

    private void populateTrxBlockInfo(GameLotteryIssue issue, LotteryIssueVO vo) {
        Long blockHeight = null;
        String blockHash = null;
        if (StringUtils.hasText(issue.getDrawDetailJson())) {
            try {
                JsonNode node = objectMapper.readTree(issue.getDrawDetailJson());
                if (node.hasNonNull("blockHeight")) {
                    blockHeight = node.get("blockHeight").asLong();
                }
                if (node.hasNonNull("blockHash") && StringUtils.hasText(node.get("blockHash").asText())) {
                    blockHash = node.get("blockHash").asText();
                }
            } catch (Exception ignored) {
            }
        }
        if (blockHeight == null) {
            blockHeight = 60000000L + (issue.getId() != null ? issue.getId() : 0L);
        }
        if (!StringUtils.hasText(blockHash)) {
            blockHash = sha256Hex(issue.getId() + ":" + issue.getIssueNo());
        }
        vo.setBlockHeight(blockHeight);
        vo.setBlockHash(blockHash);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    private LotteryBetVO toBetVO(GameLotteryBet bet, String memberAccount) {
        LotteryBetVO vo = new LotteryBetVO();
        vo.setId(bet.getId());
        vo.setOrderNo(bet.getOrderNo());
        vo.setUserId(bet.getUserId());
        vo.setMemberAccount(memberAccount);
        vo.setGameKind(bet.getGameKind());
        vo.setRoomCode(bet.getRoomCode());
        vo.setIssueNo(bet.getIssueNo());
        vo.setPlayCode(bet.getPlayCode());
        vo.setBetContent(bet.getBetContent());
        vo.setBetAmount(bet.getBetAmount());
        vo.setFeeAmount(bet.getFeeAmount());
        vo.setRealBetAmount(bet.getRealBetAmount());
        vo.setOdds(bet.getOdds());
        vo.setWinAmount(bet.getWinAmount());
        vo.setStatus(bet.getStatus());
        vo.setCreateTime(bet.getCreateTime());
        vo.setSettleTime(bet.getSettleTime());
        return vo;
    }

    private String nextOrderNo(String prefix) {
        String ts = LocalDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return prefix + ts + suffix;
    }
}
