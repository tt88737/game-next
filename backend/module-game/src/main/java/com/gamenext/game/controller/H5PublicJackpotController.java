package com.gamenext.game.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.result.Result;
import com.gamenext.game.entity.GameLotteryBet;
import com.gamenext.game.entity.GameThirdCatalog;
import com.gamenext.game.entity.GameThirdRound;
import com.gamenext.game.mapper.GameLotteryBetMapper;
import com.gamenext.game.mapper.GameThirdCatalogMapper;
import com.gamenext.game.mapper.GameThirdRoundMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/h5/public")
@RequiredArgsConstructor
public class H5PublicJackpotController {

    private static final BigDecimal JACKPOT_BASE = new BigDecimal("18654320.50");
    private static final int MIN_TICKER_SIZE = 5;
    private static final int MAX_TICKER_SIZE = 8;

    private final GameThirdRoundMapper thirdRoundMapper;
    private final GameLotteryBetMapper lotteryBetMapper;
    private final GameThirdCatalogMapper thirdCatalogMapper;
    private final MemberQueryApi memberQueryApi;

    @GetMapping("/jackpot-ticker")
    public Result<JackpotTickerVO> jackpotTicker() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        List<GameThirdRound> recentThird = thirdRoundMapper.selectList(
                new LambdaQueryWrapper<GameThirdRound>()
                        .eq(GameThirdRound::getStatus, GameThirdRound.STATUS_SETTLED)
                        .gt(GameThirdRound::getWinAmount, BigDecimal.ZERO)
                        .orderByDesc(GameThirdRound::getId)
                        .last("LIMIT 6")
        );
        List<GameLotteryBet> recentLottery = lotteryBetMapper.selectList(
                new LambdaQueryWrapper<GameLotteryBet>()
                        .eq(GameLotteryBet::getStatus, GameLotteryBet.STATUS_WIN)
                        .gt(GameLotteryBet::getWinAmount, BigDecimal.ZERO)
                        .orderByDesc(GameLotteryBet::getId)
                        .last("LIMIT 6")
        );

        Set<Long> userIds = new HashSet<>();
        recentThird.forEach(r -> {
            if (r.getUserId() != null) {
                userIds.add(r.getUserId());
            }
        });
        recentLottery.forEach(b -> {
            if (b.getUserId() != null) {
                userIds.add(b.getUserId());
            }
        });
        Map<Long, MemberBriefDTO> memberMap = userIds.isEmpty()
                ? Collections.emptyMap()
                : memberQueryApi.batchGetMembers(userIds);

        Set<String> gameCodes = recentThird.stream()
                .map(GameThirdRound::getGameCode)
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());
        Map<String, String> gameNameMap = gameCodes.isEmpty()
                ? Collections.emptyMap()
                : thirdCatalogMapper.selectList(
                        new LambdaQueryWrapper<GameThirdCatalog>()
                                .in(GameThirdCatalog::getGameCode, gameCodes)
                ).stream().collect(Collectors.toMap(
                        GameThirdCatalog::getGameCode,
                        GameThirdCatalog::getGameName,
                        (a, b) -> a
                ));

        List<RawWinner> rawWinners = new ArrayList<>();
        BigDecimal realWinSum = BigDecimal.ZERO;

        for (GameThirdRound r : recentThird) {
            MemberBriefDTO m = memberMap.get(r.getUserId());
            String account = maskAccount(m != null ? m.getAccount() : ("u" + r.getUserId()));
            String gameName = gameNameMap.getOrDefault(r.getGameCode(),
                    StringUtils.hasText(r.getGameCode()) ? r.getGameCode() : "热门电子");
            BigDecimal winAmount = safeScale(r.getWinAmount());
            BigDecimal multiplier = calcMultiplier(winAmount, r.getBetAmount());
            LocalDateTime eventTime = r.getSettleTime() != null ? r.getSettleTime() : r.getCreateTime();
            rawWinners.add(new RawWinner(account, gameName, winAmount, multiplier, eventTime));
            realWinSum = realWinSum.add(winAmount);
        }

        for (GameLotteryBet b : recentLottery) {
            MemberBriefDTO m = memberMap.get(b.getUserId());
            String account = maskAccount(m != null ? m.getAccount() : ("u" + b.getUserId()));
            String gameName = resolveLotteryName(b.getGameKind());
            BigDecimal winAmount = safeScale(b.getWinAmount());
            BigDecimal multiplier = calcMultiplier(winAmount, b.getBetAmount());
            LocalDateTime eventTime = b.getSettleTime() != null ? b.getSettleTime() : b.getCreateTime();
            rawWinners.add(new RawWinner(account, gameName, winAmount, multiplier, eventTime));
            realWinSum = realWinSum.add(winAmount);
        }

        rawWinners.sort(Comparator.comparing(
                RawWinner::eventTime,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));

        List<JackpotWinnerVO> winners = new ArrayList<>();
        for (RawWinner rw : rawWinners) {
            if (winners.size() >= MAX_TICKER_SIZE) {
                break;
            }
            winners.add(new JackpotWinnerVO(
                    rw.account(),
                    rw.gameName(),
                    rw.winAmount(),
                    rw.multiplier(),
                    formatTimeAgo(rw.eventTime(), now)
            ));
        }

        if (winners.size() < MIN_TICKER_SIZE) {
            for (JackpotWinnerVO fallback : defaultFallbackWinners()) {
                if (winners.size() >= MIN_TICKER_SIZE + 1) {
                    break;
                }
                winners.add(fallback);
            }
        }

        long secondOfDay = (System.currentTimeMillis() / 1000L) % 86400L;
        BigDecimal dynamicIncrement = BigDecimal.valueOf(secondOfDay)
                .multiply(new BigDecimal("3.78"))
                .add(realWinSum.multiply(new BigDecimal("0.15")));
        BigDecimal jackpotPool = JACKPOT_BASE.add(dynamicIncrement).setScale(2, RoundingMode.HALF_UP);

        return Result.ok(new JackpotTickerVO(jackpotPool, winners));
    }

    private static BigDecimal safeScale(BigDecimal val) {
        return val == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : val.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal calcMultiplier(BigDecimal winAmount, BigDecimal betAmount) {
        if (winAmount == null || betAmount == null || betAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return new BigDecimal("2.00");
        }
        return winAmount.divide(betAmount, 2, RoundingMode.HALF_UP);
    }

    private static String maskAccount(String account) {
        if (!StringUtils.hasText(account)) {
            return "pl***01";
        }
        String s = account.trim();
        if (s.length() <= 2) {
            return s.charAt(0) + "***";
        }
        if (s.length() <= 4) {
            return s.charAt(0) + "***" + s.charAt(s.length() - 1);
        }
        return s.substring(0, 2) + "***" + s.substring(s.length() - 2);
    }

    private static String resolveLotteryName(String gameKind) {
        if (!StringUtils.hasText(gameKind)) {
            return "极速快3";
        }
        return switch (gameKind.trim().toUpperCase(Locale.ROOT)) {
            case "FAST3", "K3" -> "极速快3";
            case "PK10" -> "极速PK10";
            case "PC28" -> "加拿大28";
            case "SSC" -> "极速时时彩";
            case "LHC" -> "香港六合彩";
            default -> gameKind.trim();
        };
    }

    private static String formatTimeAgo(LocalDateTime eventTime, LocalDateTime now) {
        if (eventTime == null) {
            return "刚刚";
        }
        long seconds = Math.max(0L, Duration.between(eventTime, now).getSeconds());
        if (seconds < 60) {
            return "刚刚";
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return minutes + "分钟前";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours + "小时前";
        }
        return (hours / 24) + "天前";
    }

    private static List<JackpotWinnerVO> defaultFallbackWinners() {
        return List.of(
                new JackpotWinnerVO("pl***60", "麻将胡了2", new BigDecimal("12850.00"), new BigDecimal("25.70"), "刚刚"),
                new JackpotWinnerVO("vi***88", "赏金女王", new BigDecimal("8640.00"), new BigDecimal("17.28"), "2分钟前"),
                new JackpotWinnerVO("lu***29", "极速快3", new BigDecimal("5400.00"), new BigDecimal("10.80"), "5分钟前"),
                new JackpotWinnerVO("km***71", "冰球突破", new BigDecimal("3920.00"), new BigDecimal("19.60"), "9分钟前"),
                new JackpotWinnerVO("zh***44", "极速PK10", new BigDecimal("2680.00"), new BigDecimal("9.85"), "14分钟前"),
                new JackpotWinnerVO("fx***19", "幸运财神", new BigDecimal("1960.00"), new BigDecimal("12.25"), "18分钟前")
        );
    }

    private record RawWinner(
            String account,
            String gameName,
            BigDecimal winAmount,
            BigDecimal multiplier,
            LocalDateTime eventTime
    ) {
    }

    public record JackpotWinnerVO(
            String account,
            String gameName,
            BigDecimal winAmount,
            BigDecimal multiplier,
            String timeAgo
    ) {
    }

    public record JackpotTickerVO(
            BigDecimal jackpotPool,
            List<JackpotWinnerVO> winners
    ) {
    }
}
