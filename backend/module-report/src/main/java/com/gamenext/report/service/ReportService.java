package com.gamenext.report.service;

import com.gamenext.common.api.PermissionQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.report.dto.AdvancedReportVO;
import com.gamenext.report.dto.AgentReportVO;
import com.gamenext.report.dto.CohortReportVO;
import com.gamenext.report.dto.DailyReportVO;
import com.gamenext.report.dto.DashboardReportVO;
import com.gamenext.report.dto.FirstWithdrawReportItemVO;
import com.gamenext.report.dto.GameReportVO;
import com.gamenext.report.dto.LoginActiveReportVO;
import com.gamenext.report.dto.LtvLifecycleReportItemVO;
import com.gamenext.report.dto.PendingCountsVO;
import com.gamenext.report.dto.RewardOverviewReportItemVO;
import com.gamenext.report.dto.SafeDailyReportItemVO;
import com.gamenext.report.dto.TrialRoiReportItemVO;
import com.gamenext.report.dto.WithdrawTurnoverReportItemVO;
import com.gamenext.report.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private static final int MAX_DAILY_RANGE_DAYS = 90;

    private final ReportMapper reportMapper;
    private final PermissionQueryApi permissionQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;

    public DashboardReportVO getDashboard() {
        return getDashboard(true);
    }

    public DashboardReportVO getDashboard(boolean excludeTest) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();

        DashboardReportVO vo = new DashboardReportVO();

        // 今日核心指标
        vo.setTodayRegisterCount(reportMapper.countRegister(todayStart, tomorrowStart, excludeTest));
        vo.setTodayRechargeAmount(safeAmount(reportMapper.sumRecharge(todayStart, tomorrowStart, excludeTest)));
        vo.setTodayWithdrawAmount(safeAmount(reportMapper.sumWithdraw(todayStart, tomorrowStart, excludeTest)));
        ReportMapper.BetSummaryRow todayLottery = reportMapper.sumLotteryStats(todayStart, tomorrowStart, excludeTest);
        ReportMapper.BetSummaryRow todayThird = reportMapper.sumThirdStats(todayStart, tomorrowStart, excludeTest);
        BigDecimal todayValidBet = safeBet(todayLottery).add(safeBet(todayThird));
        BigDecimal todayWinAmount = safeWin(todayLottery).add(safeWin(todayThird));
        vo.setTodayValidBet(todayValidBet);
        vo.setTodayWinAmount(todayWinAmount);
        vo.setTodayNetProfit(todayValidBet.subtract(todayWinAmount));

        // 累计核心指标
        vo.setTotalRegisterCount(reportMapper.countRegister(null, null, excludeTest));
        vo.setTotalRechargeAmount(safeAmount(reportMapper.sumRecharge(null, null, excludeTest)));
        vo.setTotalWithdrawAmount(safeAmount(reportMapper.sumWithdraw(null, null, excludeTest)));
        ReportMapper.BetSummaryRow totalLottery = reportMapper.sumLotteryStats(null, null, excludeTest);
        ReportMapper.BetSummaryRow totalThird = reportMapper.sumThirdStats(null, null, excludeTest);
        BigDecimal totalValidBet = safeBet(totalLottery).add(safeBet(totalThird));
        BigDecimal totalWinAmount = safeWin(totalLottery).add(safeWin(totalThird));
        vo.setTotalValidBet(totalValidBet);
        vo.setTotalWinAmount(totalWinAmount);
        vo.setTotalNetProfit(totalValidBet.subtract(totalWinAmount));

        // 实时待办统计
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        vo.setPendingRechargeCount(reportMapper.countPendingRecharge());
        vo.setPendingWithdrawCount(reportMapper.countPendingWithdraw());
        vo.setPendingReplenishCount(reportMapper.countPendingReplenish());
        vo.setPendingWorkOrderCount(reportMapper.countPendingWorkOrder());
        vo.setCircuitOpenChannelCount(reportMapper.countCircuitOpenChannels(nowUtc));

        return vo;
    }

    /**
     * 轻量实时待办角标计数：逐项按按钮级权限收敛，无权限项返回 0。
     */
    public PendingCountsVO getPendingCounts() {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        long recharge = permissionQueryApi.hasPermission("finance:recharge:list")
                ? reportMapper.countPendingRecharge() : 0L;
        long withdraw = permissionQueryApi.hasPermission("finance:withdraw:list")
                ? reportMapper.countPendingWithdraw() : 0L;
        long replenish = permissionQueryApi.hasPermission("ops:replenish:list")
                ? reportMapper.countPendingReplenish() : 0L;
        long workOrder = permissionQueryApi.hasPermission("ops:workorder:list")
                ? reportMapper.countPendingWorkOrder() : 0L;
        long circuitOpen = permissionQueryApi.hasPermission("finance:channel:list")
                ? reportMapper.countCircuitOpenChannels(nowUtc) : 0L;

        int rawPoll = sysConfigQueryApi.getDecimal("admin_todo_poll_interval_seconds", new BigDecimal("30")).intValue();
        int pollSeconds = Math.max(10, Math.min(rawPoll, 300));

        return PendingCountsVO.builder()
                .pendingRechargeCount(recharge)
                .pendingWithdrawCount(withdraw)
                .pendingReplenishCount(replenish)
                .pendingWorkOrderCount(workOrder)
                .circuitOpenChannelCount(circuitOpen)
                .totalPendingCount(recharge + withdraw + replenish + workOrder + circuitOpen)
                .pollIntervalSeconds(pollSeconds)
                .serverTime(Instant.now().toString())
                .build();
    }

    public List<DailyReportVO> getDailyReport(LocalDate startDate, LocalDate endDate) {
        return getDailyReport(startDate, endDate, true);
    }

    public List<DailyReportVO> getDailyReport(LocalDate startDate, LocalDate endDate, boolean excludeTest) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate end = endDate != null ? endDate : today;
        LocalDate start = startDate != null ? startDate : end.minusDays(6);

        if (end.isBefore(start)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_DAILY_RANGE_DAYS) {
            throw new BizException(ErrorCode.PARAM_ERROR, "查询日期跨度不能超过 90 天");
        }

        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        Map<LocalDate, Long> regMap = new HashMap<>();
        for (ReportMapper.DailyCountRow row : reportMapper.dailyRegister(startTime, endTime, excludeTest)) {
            regMap.put(row.getStatDate(), row.getCnt());
        }
        Map<LocalDate, BigDecimal> rechargeMap = toAmountMap(reportMapper.dailyRecharge(startTime, endTime, excludeTest));
        Map<LocalDate, BigDecimal> withdrawMap = toAmountMap(reportMapper.dailyWithdraw(startTime, endTime, excludeTest));

        Map<LocalDate, BigDecimal> validBetMap = new HashMap<>();
        Map<LocalDate, BigDecimal> winAmountMap = new HashMap<>();
        accumulateBetRows(reportMapper.dailyLotteryBet(startTime, endTime, excludeTest), validBetMap, winAmountMap);
        accumulateBetRows(reportMapper.dailyThirdRound(startTime, endTime, excludeTest), validBetMap, winAmountMap);

        List<DailyReportVO> result = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            DailyReportVO item = new DailyReportVO();
            item.setStatDate(d.toString());
            item.setRegisterCount(regMap.getOrDefault(d, 0L));
            item.setRechargeAmount(rechargeMap.getOrDefault(d, BigDecimal.ZERO));
            item.setWithdrawAmount(withdrawMap.getOrDefault(d, BigDecimal.ZERO));
            BigDecimal validBet = validBetMap.getOrDefault(d, BigDecimal.ZERO);
            BigDecimal winAmount = winAmountMap.getOrDefault(d, BigDecimal.ZERO);
            item.setValidBet(validBet);
            item.setWinAmount(winAmount);
            item.setNetProfit(validBet.subtract(winAmount));
            result.add(item);
        }
        return result;
    }

    public PageResult<AgentReportVO> pageAgentReport(String account, PageQuery query) {
        long total = reportMapper.countAgent(account);
        if (total == 0) {
            return PageResult.of(List.of(), 0, query.getPageNo(), query.getPageSize());
        }
        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<AgentReportVO> records = reportMapper.selectAgentPage(account, offset, query.getPageSize());
        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }

    public AdvancedReportVO getAdvancedReport(int days) {
        if (days < 1 || days > MAX_DAILY_RANGE_DAYS) {
            throw new BizException(ErrorCode.PARAM_ERROR, "统计天数须在 1-90 之间");
        }

        AdvancedReportVO vo = new AdvancedReportVO();
        vo.setDepositTiers(buildDepositTiers());
        vo.setSafeDaily(buildSafeDaily(days));
        vo.setRetentionSummary(buildRetentionSummary());
        return vo;
    }

    private AdvancedReportVO.DepositTiers buildDepositTiers() {
        ReportMapper.DepositTiersRow row = reportMapper.aggregateDepositTiers();
        AdvancedReportVO.DepositTiers tiers = new AdvancedReportVO.DepositTiers();
        if (row == null) {
            tiers.setFirstDepositUsers(0L);
            tiers.setFirstDepositAmount(BigDecimal.ZERO);
            tiers.setSecondDepositUsers(0L);
            tiers.setSecondDepositAmount(BigDecimal.ZERO);
            tiers.setThirdPlusDepositUsers(0L);
            tiers.setThirdPlusDepositAmount(BigDecimal.ZERO);
            return tiers;
        }
        tiers.setFirstDepositUsers(row.getFirstDepositUsers());
        tiers.setFirstDepositAmount(safeAmount(row.getFirstDepositAmount()));
        tiers.setSecondDepositUsers(row.getSecondDepositUsers());
        tiers.setSecondDepositAmount(safeAmount(row.getSecondDepositAmount()));
        tiers.setThirdPlusDepositUsers(row.getThirdPlusDepositUsers());
        tiers.setThirdPlusDepositAmount(safeAmount(row.getThirdPlusDepositAmount()));
        return tiers;
    }

    private List<AdvancedReportVO.SafeDailyItem> buildSafeDaily(int days) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = today.minusDays(days - 1L);
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = today.plusDays(1).atStartOfDay();

        Map<LocalDate, ReportMapper.SafeDailyRow> rowMap = new HashMap<>();
        for (ReportMapper.SafeDailyRow row : reportMapper.dailySafeStats(startTime, endTime)) {
            rowMap.put(row.getStatDate(), row);
        }

        List<AdvancedReportVO.SafeDailyItem> list = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(today); d = d.plusDays(1)) {
            ReportMapper.SafeDailyRow row = rowMap.get(d);
            AdvancedReportVO.SafeDailyItem item = new AdvancedReportVO.SafeDailyItem();
            item.setStatDate(d.toString());
            item.setDepositAmount(row == null ? BigDecimal.ZERO : safeAmount(row.getDepositAmount()));
            item.setWithdrawAmount(row == null ? BigDecimal.ZERO : safeAmount(row.getWithdrawAmount()));
            item.setInterestPaid(row == null ? BigDecimal.ZERO : safeAmount(row.getInterestPaid()));
            list.add(item);
        }
        return list;
    }

    private AdvancedReportVO.RetentionSummary buildRetentionSummary() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDateTime sevenDaysAgoStart = today.minusDays(6).atStartOfDay();

        AdvancedReportVO.RetentionSummary summary = new AdvancedReportVO.RetentionSummary();
        summary.setTotalMembers(reportMapper.countTotalMembers());
        summary.setActiveToday(reportMapper.countActiveMembers(todayStart, tomorrowStart));
        summary.setActive7d(reportMapper.countActiveMembers(sevenDaysAgoStart, tomorrowStart));
        summary.setRechargedMembers(reportMapper.countRechargedMembers());
        return summary;
    }

    public List<GameReportVO> getGameReport(LocalDate startDate,
                                            LocalDate endDate,
                                            String gameType,
                                            boolean excludeTest) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        LocalDateTime startTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endTime = endDate != null ? endDate.plusDays(1).atStartOfDay() : null;

        String normalizedType = StringUtils.hasText(gameType) ? gameType.trim().toUpperCase() : "ALL";
        List<GameReportVO> result = new ArrayList<>();
        if ("ALL".equals(normalizedType) || "LOTTERY".equals(normalizedType)) {
            for (ReportMapper.GameStatsRow row : reportMapper.aggregateLotteryGameReport(startTime, endTime, excludeTest)) {
                result.add(toGameReportVO("LOTTERY", row, resolveLotteryName(row.getGameCode())));
            }
        }
        if ("ALL".equals(normalizedType) || "THIRD".equals(normalizedType)) {
            for (ReportMapper.GameStatsRow row : reportMapper.aggregateThirdGameReport(startTime, endTime, excludeTest)) {
                String name = StringUtils.hasText(row.getGameName()) ? row.getGameName() : row.getGameCode();
                result.add(toGameReportVO("THIRD", row, name));
            }
        }
        result.sort(Comparator.comparing(GameReportVO::getValidBet, Comparator.reverseOrder())
                .thenComparing(GameReportVO::getBetCount, Comparator.reverseOrder()));
        return result;
    }

    public byte[] exportGameReportCsv(LocalDate startDate,
                                      LocalDate endDate,
                                      String gameType,
                                      boolean excludeTest) {
        List<GameReportVO> rows = getGameReport(startDate, endDate, gameType, excludeTest);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("游戏类型,游戏编码,游戏名称,注单数,投注人数,有效投注,派奖金额,平台盈亏,返奖率(%)\n");
        for (GameReportVO row : rows) {
            sb.append(csvCell(row.getGameType())).append(',')
                    .append(csvCell(row.getGameCode())).append(',')
                    .append(csvCell(row.getGameName())).append(',')
                    .append(row.getBetCount()).append(',')
                    .append(row.getPlayerCount()).append(',')
                    .append(row.getValidBet().toPlainString()).append(',')
                    .append(row.getWinAmount().toPlainString()).append(',')
                    .append(row.getNetProfit().toPlainString()).append(',')
                    .append(row.getRtp().toPlainString()).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private GameReportVO toGameReportVO(String gameType, ReportMapper.GameStatsRow row, String gameName) {
        BigDecimal validBet = safeAmount(row.getValidBet());
        BigDecimal winAmount = safeAmount(row.getWinAmount());
        BigDecimal netProfit = validBet.subtract(winAmount);
        BigDecimal rtp = validBet.compareTo(BigDecimal.ZERO) > 0
                ? winAmount.multiply(new BigDecimal("100")).divide(validBet, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        GameReportVO vo = new GameReportVO();
        vo.setGameType(gameType);
        vo.setGameCode(row.getGameCode());
        vo.setGameName(gameName);
        vo.setBetCount(row.getBetCount());
        vo.setPlayerCount(row.getPlayerCount());
        vo.setValidBet(validBet);
        vo.setWinAmount(winAmount);
        vo.setNetProfit(netProfit);
        vo.setRtp(rtp);
        return vo;
    }

    private String resolveLotteryName(String gameKind) {
        if (!StringUtils.hasText(gameKind)) {
            return "";
        }
        return switch (gameKind.trim().toUpperCase()) {
            case "PK10" -> "极速赛车";
            case "SSC" -> "极速时时彩";
            case "K3" -> "极速快三";
            case "LHC" -> "极速六合彩";
            case "DRAGON_TIGER" -> "龙虎斗";
            case "FT" -> "幸运飞艇";
            default -> gameKind;
        };
    }

    private String csvCell(String val) {
        if (val == null) {
            return "";
        }
        String escaped = val.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }

    private Map<LocalDate, BigDecimal> toAmountMap(List<ReportMapper.DailyAmountRow> rows) {
        Map<LocalDate, BigDecimal> map = new HashMap<>();
        for (ReportMapper.DailyAmountRow row : rows) {
            map.put(row.getStatDate(), safeAmount(row.getAmount()));
        }
        return map;
    }

    private void accumulateBetRows(List<ReportMapper.DailyBetRow> rows,
                                   Map<LocalDate, BigDecimal> validBetMap,
                                   Map<LocalDate, BigDecimal> winAmountMap) {
        for (ReportMapper.DailyBetRow row : rows) {
            validBetMap.merge(row.getStatDate(), safeAmount(row.getValidBet()), BigDecimal::add);
            winAmountMap.merge(row.getStatDate(), safeAmount(row.getWinAmount()), BigDecimal::add);
        }
    }

    private BigDecimal safeAmount(BigDecimal val) {
        return val != null ? val : BigDecimal.ZERO;
    }

    private BigDecimal safeBet(ReportMapper.BetSummaryRow row) {
        return row != null && row.getValidBet() != null ? row.getValidBet() : BigDecimal.ZERO;
    }

    private BigDecimal safeWin(ReportMapper.BetSummaryRow row) {
        return row != null && row.getWinAmount() != null ? row.getWinAmount() : BigDecimal.ZERO;
    }

    public List<CohortReportVO> getCohortReport(int days, String channelCode) {
        if (days < 1 || days > MAX_DAILY_RANGE_DAYS) {
            throw new BizException(ErrorCode.PARAM_ERROR, "统计天数须在 1-90 之间");
        }
        String normChannel = StringUtils.hasText(channelCode) ? channelCode.trim() : null;
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = today.minusDays(days - 1L);
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = today.plusDays(1).atStartOfDay();

        Map<LocalDate, Long> regCountMap = new HashMap<>();
        for (ReportMapper.CohortRegRow row : reportMapper.dailyCohortRegister(startTime, endTime, normChannel)) {
            if (row.getRegDate() != null) {
                regCountMap.put(row.getRegDate(), row.getRegCount());
            }
        }

        Map<LocalDate, Map<Long, Long>> retentionMap = new HashMap<>();
        for (ReportMapper.CohortLoginRow row : reportMapper.dailyCohortRetention(startTime, endTime, normChannel)) {
            if (row.getRegDate() == null || row.getLoginDate() == null) {
                continue;
            }
            long diff = ChronoUnit.DAYS.between(row.getRegDate(), row.getLoginDate());
            if (diff == 1 || diff == 3 || diff == 7 || diff == 14 || diff == 30) {
                retentionMap.computeIfAbsent(row.getRegDate(), k -> new HashMap<>())
                        .put(diff, row.getActiveCount());
            }
        }

        List<CohortReportVO> result = new ArrayList<>();
        for (LocalDate d = today; !d.isBefore(start); d = d.minusDays(1)) {
            long regCount = regCountMap.getOrDefault(d, 0L);
            Map<Long, Long> dayMap = retentionMap.getOrDefault(d, Map.of());
            long d1 = dayMap.getOrDefault(1L, 0L);
            long d3 = dayMap.getOrDefault(3L, 0L);
            long d7 = dayMap.getOrDefault(7L, 0L);
            long d14 = dayMap.getOrDefault(14L, 0L);
            long d30 = dayMap.getOrDefault(30L, 0L);

            CohortReportVO vo = new CohortReportVO();
            vo.setRegDate(d.toString());
            vo.setRegCount(regCount);
            vo.setD1Count(d1);
            vo.setD3Count(d3);
            vo.setD7Count(d7);
            vo.setD14Count(d14);
            vo.setD30Count(d30);
            vo.setD1Rate(calcRate(d1, regCount));
            vo.setD3Rate(calcRate(d3, regCount));
            vo.setD7Rate(calcRate(d7, regCount));
            vo.setD14Rate(calcRate(d14, regCount));
            vo.setD30Rate(calcRate(d30, regCount));
            result.add(vo);
        }
        return result;
    }

    private BigDecimal calcRate(long activeCount, long regCount) {
        if (regCount <= 0 || activeCount <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(activeCount)
                .multiply(new BigDecimal("100"))
                .divide(BigDecimal.valueOf(regCount), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal calcPercent(BigDecimal part, BigDecimal total) {
        if (part == null || total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return part.multiply(new BigDecimal("100"))
                .divide(total, 2, RoundingMode.HALF_UP);
    }

    private LocalDate[] resolveDateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate end = endDate != null ? endDate : today;
        LocalDate start = startDate != null ? startDate : end.minusDays(6);
        if (end.isBefore(start)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_DAILY_RANGE_DAYS) {
            throw new BizException(ErrorCode.PARAM_ERROR, "查询日期跨度不能超过 90 天");
        }
        return new LocalDate[]{start, end};
    }

    // ===================== Spec 44: 全维度经营与财务专项报表 =====================

    public List<FirstWithdrawReportItemVO> getFirstWithdrawReport(LocalDate startDate,
                                                                  LocalDate endDate,
                                                                  boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDate start = range[0];
        LocalDate end = range[1];
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        Map<LocalDate, ReportMapper.FirstWithdrawDailyRow> rowMap = new HashMap<>();
        for (ReportMapper.FirstWithdrawDailyRow row : reportMapper.dailyFirstWithdraw(startTime, endTime, excludeTest)) {
            if (row.getStatDate() != null) {
                rowMap.put(row.getStatDate(), row);
            }
        }

        List<FirstWithdrawReportItemVO> result = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            ReportMapper.FirstWithdrawDailyRow row = rowMap.get(d);
            long firstUsers = row == null ? 0L : row.getFirstWithdrawUsers();
            long totalUsers = row == null ? 0L : row.getTotalWithdrawUsers();
            BigDecimal firstAmt = row == null ? BigDecimal.ZERO : safeAmount(row.getFirstWithdrawAmount());
            BigDecimal totalAmt = row == null ? BigDecimal.ZERO : safeAmount(row.getTotalWithdrawAmount());

            FirstWithdrawReportItemVO vo = new FirstWithdrawReportItemVO();
            vo.setStatDate(d.toString());
            vo.setFirstWithdrawUsers(firstUsers);
            vo.setFirstWithdrawAmount(firstAmt);
            vo.setTotalWithdrawUsers(totalUsers);
            vo.setTotalWithdrawAmount(totalAmt);
            vo.setFirstWithdrawUserRatio(calcRate(firstUsers, totalUsers));
            vo.setFirstWithdrawAmountRatio(calcPercent(firstAmt, totalAmt));
            result.add(vo);
        }
        return result;
    }

    public List<WithdrawTurnoverReportItemVO> getWithdrawTurnoverReport(LocalDate startDate,
                                                                        LocalDate endDate,
                                                                        boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDate start = range[0];
        LocalDate end = range[1];
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        Map<LocalDate, ReportMapper.WithdrawStatsDailyRow> wMap = new HashMap<>();
        for (ReportMapper.WithdrawStatsDailyRow row : reportMapper.dailyWithdrawStats(startTime, endTime, excludeTest)) {
            if (row.getStatDate() != null) {
                wMap.put(row.getStatDate(), row);
            }
        }

        Map<LocalDate, BigDecimal> validBetMap = new HashMap<>();
        Map<LocalDate, BigDecimal> winDummyMap = new HashMap<>();
        accumulateBetRows(reportMapper.dailyLotteryBet(startTime, endTime, excludeTest), validBetMap, winDummyMap);
        accumulateBetRows(reportMapper.dailyThirdRound(startTime, endTime, excludeTest), validBetMap, winDummyMap);

        List<WithdrawTurnoverReportItemVO> result = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            ReportMapper.WithdrawStatsDailyRow row = wMap.get(d);
            long totalCount = row == null ? 0L : row.getTotalCount();
            long approvedCount = row == null ? 0L : row.getApprovedCount();
            long rejectedCount = row == null ? 0L : row.getRejectedCount();
            long pendingCount = row == null ? 0L : row.getPendingCount();
            BigDecimal withdrawAmount = row == null ? BigDecimal.ZERO : safeAmount(row.getWithdrawAmount());
            BigDecimal appliedAmount = row == null ? BigDecimal.ZERO : safeAmount(row.getAppliedAmount());
            BigDecimal turnover = validBetMap.getOrDefault(d, BigDecimal.ZERO);

            WithdrawTurnoverReportItemVO vo = new WithdrawTurnoverReportItemVO();
            vo.setStatDate(d.toString());
            vo.setTotalCount(totalCount);
            vo.setApprovedCount(approvedCount);
            vo.setRejectedCount(rejectedCount);
            vo.setPendingCount(pendingCount);
            vo.setPassRate(calcRate(approvedCount, totalCount));
            vo.setWithdrawAmount(withdrawAmount);
            vo.setAppliedAmount(appliedAmount);
            vo.setValidBetTurnover(turnover);
            vo.setTurnoverToWithdrawRatio(withdrawAmount.compareTo(BigDecimal.ZERO) > 0
                    ? turnover.divide(withdrawAmount, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            result.add(vo);
        }
        return result;
    }

    public List<RewardOverviewReportItemVO> getRewardOverviewReport(LocalDate startDate,
                                                                    LocalDate endDate,
                                                                    boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDate start = range[0];
        LocalDate end = range[1];
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        Map<LocalDate, ReportMapper.RewardDailyRow> rowMap = new HashMap<>();
        for (ReportMapper.RewardDailyRow row : reportMapper.dailyRewardOverview(startTime, endTime, excludeTest)) {
            if (row.getStatDate() != null) {
                rowMap.put(row.getStatDate(), row);
            }
        }

        List<RewardOverviewReportItemVO> result = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            ReportMapper.RewardDailyRow row = rowMap.get(d);
            BigDecimal activity = row == null ? BigDecimal.ZERO : safeAmount(row.getActivityAmount());
            BigDecimal vip = row == null ? BigDecimal.ZERO : safeAmount(row.getVipAmount());
            BigDecimal wash = row == null ? BigDecimal.ZERO : safeAmount(row.getWashAmount());
            BigDecimal rebate = row == null ? BigDecimal.ZERO : safeAmount(row.getRebateAmount());
            BigDecimal discount = row == null ? BigDecimal.ZERO : safeAmount(row.getDiscountAmount());
            BigDecimal total = activity.add(vip).add(wash).add(rebate).add(discount);

            RewardOverviewReportItemVO vo = new RewardOverviewReportItemVO();
            vo.setStatDate(d.toString());
            vo.setActivityAmount(activity);
            vo.setActivityRatio(calcPercent(activity, total));
            vo.setVipAmount(vip);
            vo.setVipRatio(calcPercent(vip, total));
            vo.setWashAmount(wash);
            vo.setWashRatio(calcPercent(wash, total));
            vo.setRebateAmount(rebate);
            vo.setRebateRatio(calcPercent(rebate, total));
            vo.setDiscountAmount(discount);
            vo.setDiscountRatio(calcPercent(discount, total));
            vo.setTotalAmount(total);
            result.add(vo);
        }
        return result;
    }

    public List<SafeDailyReportItemVO> getSafeDailyReport(LocalDate startDate,
                                                          LocalDate endDate,
                                                          boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDate start = range[0];
        LocalDate end = range[1];
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        Map<LocalDate, ReportMapper.SafeDailyDetailRow> rowMap = new HashMap<>();
        for (ReportMapper.SafeDailyDetailRow row : reportMapper.dailySafeDetailStats(startTime, endTime, excludeTest)) {
            if (row.getStatDate() != null) {
                rowMap.put(row.getStatDate(), row);
            }
        }

        List<SafeDailyReportItemVO> result = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            ReportMapper.SafeDailyDetailRow row = rowMap.get(d);
            BigDecimal deposit = row == null ? BigDecimal.ZERO : safeAmount(row.getDepositAmount());
            BigDecimal withdraw = row == null ? BigDecimal.ZERO : safeAmount(row.getWithdrawAmount());
            BigDecimal interest = row == null ? BigDecimal.ZERO : safeAmount(row.getInterestPaid());

            SafeDailyReportItemVO vo = new SafeDailyReportItemVO();
            vo.setStatDate(d.toString());
            vo.setDepositAmount(deposit);
            vo.setWithdrawAmount(withdraw);
            vo.setNetFlow(deposit.subtract(withdraw));
            vo.setInterestPaid(interest);
            vo.setDepositCount(row == null ? 0L : row.getDepositCount());
            vo.setWithdrawCount(row == null ? 0L : row.getWithdrawCount());
            vo.setInterestUsers(row == null ? 0L : row.getInterestUsers());
            result.add(vo);
        }
        return result;
    }

    public List<LtvLifecycleReportItemVO> getLtvLifecycleReport(LocalDate startDate,
                                                                LocalDate endDate,
                                                                String channelCode,
                                                                boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDateTime startTime = range[0].atStartOfDay();
        LocalDateTime endTime = range[1].plusDays(1).atStartOfDay();
        String normChannel = StringUtils.hasText(channelCode) ? channelCode.trim() : null;

        List<ReportMapper.LtvLifecycleRow> rows = reportMapper.aggregateLtvLifecycle(
                startTime, endTime, normChannel, excludeTest);
        List<LtvLifecycleReportItemVO> result = new ArrayList<>();
        for (ReportMapper.LtvLifecycleRow row : rows) {
            BigDecimal recharge = safeAmount(row.getTotalRecharge());
            BigDecimal withdraw = safeAmount(row.getTotalWithdraw());
            long regCount = row.getRegisterCount();
            long payingUsers = row.getPayingUsers();

            LtvLifecycleReportItemVO vo = new LtvLifecycleReportItemVO();
            vo.setRegDate(row.getRegDate() != null ? row.getRegDate().toString() : "");
            vo.setChannelCode(row.getChannelCode());
            vo.setRegisterCount(regCount);
            vo.setPayingUsers(payingUsers);
            vo.setTotalRecharge(recharge);
            vo.setTotalWithdraw(withdraw);
            vo.setNetContribution(recharge.subtract(withdraw));
            vo.setArpu(regCount > 0
                    ? recharge.divide(BigDecimal.valueOf(regCount), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            vo.setArppu(payingUsers > 0
                    ? recharge.divide(BigDecimal.valueOf(payingUsers), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            vo.setPayRate(calcRate(payingUsers, regCount));
            result.add(vo);
        }
        return result;
    }

    public List<TrialRoiReportItemVO> getTrialRoiReport(LocalDate startDate,
                                                        LocalDate endDate,
                                                        boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDateTime startTime = range[0].atStartOfDay();
        LocalDateTime endTime = range[1].plusDays(1).atStartOfDay();

        Map<String, ReportMapper.ChannelMetaRow> metaMap = new LinkedHashMap<>();
        for (ReportMapper.ChannelMetaRow meta : reportMapper.listChannelMetas()) {
            if (StringUtils.hasText(meta.getChannelCode())) {
                metaMap.put(meta.getChannelCode().trim(), meta);
            }
        }

        Map<String, ReportMapper.TrialRoiChannelRow> statMap = new LinkedHashMap<>();
        for (ReportMapper.TrialRoiChannelRow row : reportMapper.aggregateTrialRoiByChannel(startTime, endTime, excludeTest)) {
            if (StringUtils.hasText(row.getChannelCode())) {
                statMap.put(row.getChannelCode().trim(), row);
            }
        }

        Map<String, Boolean> allCodes = new LinkedHashMap<>();
        for (String code : metaMap.keySet()) {
            allCodes.put(code, Boolean.TRUE);
        }
        for (String code : statMap.keySet()) {
            allCodes.put(code, Boolean.TRUE);
        }

        List<TrialRoiReportItemVO> result = new ArrayList<>();
        for (String code : allCodes.keySet()) {
            ReportMapper.ChannelMetaRow meta = metaMap.get(code);
            ReportMapper.TrialRoiChannelRow stat = statMap.get(code);

            BigDecimal adCost = meta != null ? safeAmount(meta.getAdCost()) : BigDecimal.ZERO;
            String channelName = meta != null && StringUtils.hasText(meta.getChannelName()) ? meta.getChannelName() : code;
            long regCount = stat == null ? 0L : stat.getRegisterCount();
            long trialUsers = stat == null ? 0L : stat.getTrialUsers();
            long firstDepositUsers = stat == null ? 0L : stat.getFirstDepositUsers();
            BigDecimal totalRecharge = stat == null ? BigDecimal.ZERO : safeAmount(stat.getTotalRecharge());
            BigDecimal totalWithdraw = stat == null ? BigDecimal.ZERO : safeAmount(stat.getTotalWithdraw());

            TrialRoiReportItemVO vo = new TrialRoiReportItemVO();
            vo.setChannelCode(code);
            vo.setChannelName(channelName);
            vo.setAdCost(adCost);
            vo.setTrialUsers(trialUsers);
            vo.setRegisterCount(regCount);
            vo.setFirstDepositUsers(firstDepositUsers);
            vo.setTotalRecharge(totalRecharge);
            vo.setTotalWithdraw(totalWithdraw);
            vo.setNetRevenue(totalRecharge.subtract(totalWithdraw));
            vo.setTrialToRegRate(calcRate(regCount, trialUsers));
            vo.setRegToDepositRate(calcRate(firstDepositUsers, regCount));
            vo.setRoi(adCost.compareTo(BigDecimal.ZERO) > 0
                    ? totalRecharge.subtract(adCost).multiply(new BigDecimal("100"))
                            .divide(adCost, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            result.add(vo);
        }

        result.sort(Comparator.comparing(TrialRoiReportItemVO::getTotalRecharge, Comparator.reverseOrder())
                .thenComparing(TrialRoiReportItemVO::getRegisterCount, Comparator.reverseOrder()));
        return result;
    }

    public LoginActiveReportVO getLoginActiveReport(LocalDate startDate,
                                                    LocalDate endDate,
                                                    boolean excludeTest) {
        LocalDate[] range = resolveDateRange(startDate, endDate);
        LocalDate start = range[0];
        LocalDate end = range[1];
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        Map<LocalDate, ReportMapper.LoginActiveDailyRow> rowMap = new HashMap<>();
        for (ReportMapper.LoginActiveDailyRow row : reportMapper.dailyLoginActiveStats(startTime, endTime, excludeTest)) {
            if (row.getStatDate() != null) {
                rowMap.put(row.getStatDate(), row);
            }
        }

        List<LoginActiveReportVO.DailyLoginActiveItem> dailyStats = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            ReportMapper.LoginActiveDailyRow row = rowMap.get(d);
            long dau = row == null ? 0L : row.getDau();
            long loginCount = row == null ? 0L : row.getLoginCount();
            long failCount = row == null ? 0L : row.getFailCount();

            LoginActiveReportVO.DailyLoginActiveItem item = new LoginActiveReportVO.DailyLoginActiveItem();
            item.setStatDate(d.toString());
            item.setDau(dau);
            item.setLoginCount(loginCount);
            item.setFailCount(failCount);
            item.setAvgLoginFreq(dau > 0
                    ? BigDecimal.valueOf(loginCount).divide(BigDecimal.valueOf(dau), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            dailyStats.add(item);
        }

        Map<String, List<ReportMapper.MemberPhoneRow>> phoneGroups = new LinkedHashMap<>();
        for (ReportMapper.MemberPhoneRow m : reportMapper.listMemberPhones(excludeTest)) {
            if (!StringUtils.hasText(m.getPhone())) {
                continue;
            }
            String normPhone = m.getPhone().trim();
            phoneGroups.computeIfAbsent(normPhone, k -> new ArrayList<>()).add(m);
        }

        List<LoginActiveReportVO.SamePhoneAlertItem> samePhoneAlerts = new ArrayList<>();
        for (Map.Entry<String, List<ReportMapper.MemberPhoneRow>> entry : phoneGroups.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            LoginActiveReportVO.SamePhoneAlertItem alert = new LoginActiveReportVO.SamePhoneAlertItem();
            alert.setPhone(entry.getKey());
            alert.setAccountCount(entry.getValue().size());
            alert.setUserIds(entry.getValue().stream().map(ReportMapper.MemberPhoneRow::getId).toList());
            alert.setAccounts(entry.getValue().stream().map(ReportMapper.MemberPhoneRow::getAccount).toList());
            samePhoneAlerts.add(alert);
        }
        samePhoneAlerts.sort(Comparator.comparingInt(LoginActiveReportVO.SamePhoneAlertItem::getAccountCount).reversed());

        LoginActiveReportVO vo = new LoginActiveReportVO();
        vo.setDailyStats(dailyStats);
        vo.setSamePhoneAlerts(samePhoneAlerts);
        return vo;
    }
}
