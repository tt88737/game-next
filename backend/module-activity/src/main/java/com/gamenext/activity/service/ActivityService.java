package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.activity.dto.AuditRemarkReq;
import com.gamenext.activity.dto.ChampionshipCreateReq;
import com.gamenext.activity.dto.ChampionshipVO;
import com.gamenext.activity.dto.NewUserApplyReq;
import com.gamenext.activity.dto.NewUserClaimReq;
import com.gamenext.activity.entity.ActChampionship;
import com.gamenext.activity.entity.ActChampionshipEntry;
import com.gamenext.activity.entity.ActNewUserGift;
import com.gamenext.activity.entity.ActRewardClaim;
import com.gamenext.activity.entity.ActTierConfig;
import com.gamenext.activity.entity.ActTurntableSlot;
import com.gamenext.activity.entity.MallScoreAccount;
import com.gamenext.activity.entity.MallScoreLedger;
import com.gamenext.activity.mapper.ActChampionshipEntryMapper;
import com.gamenext.activity.mapper.ActChampionshipMapper;
import com.gamenext.activity.mapper.ActNewUserGiftMapper;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.activity.mapper.ActTierConfigMapper;
import com.gamenext.activity.mapper.ActTurntableSlotMapper;
import com.gamenext.activity.mapper.MallScoreAccountMapper;
import com.gamenext.activity.mapper.MallScoreLedgerMapper;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.RechargeStatsDTO;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ActivityService {

    public static final String ACT_CHECK_IN = "CHECK_IN";
    public static final String ACT_CHECK_IN_MAKEUP = "CHECK_IN_MAKEUP";
    public static final String ACT_FIRST_RECHARGE = "FIRST_RECHARGE";
    public static final String ACT_TURNTABLE = "TURNTABLE";
    public static final String ACT_NEW_USER = "NEW_USER";
    public static final String ACT_BIND_CARD = "BIND_CARD";
    public static final String ACT_OLD_MEMBER_RETURN = "OLD_MEMBER_RETURN";
    public static final String ACT_APP_INSTALL_BONUS = "APP_INSTALL_BONUS";

    private static final BigDecimal DEFAULT_BIND_CARD_BONUS = new BigDecimal("8.00");
    private static final int DEFAULT_RETURN_DAYS = 7;
    private static final BigDecimal DEFAULT_RETURN_BONUS = new BigDecimal("18.00");
    private static final long DEFAULT_CHECKIN_MAKEUP_SCORE_COST = 50L;
    private static final BigDecimal DEFAULT_APP_INSTALL_BONUS = new BigDecimal("8.00");
    private static final Set<String> ALLOWED_INSTALL_CLIENT_MODES = Set.of(
            "pwa-standalone", "capacitor-android", "capacitor-ios"
    );
    private static final Pattern DEVICE_FP_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{8,128}$");
    private static final long MAX_INSTALL_BONUS_PER_IP = 3L;

    private static final BigDecimal DEFAULT_CHECK_IN_MIN_RECHARGE = new BigDecimal("100");
    private static final List<BigDecimal> CHECK_IN_REWARDS = List.of(
            new BigDecimal("10.00"),
            new BigDecimal("20.00"),
            new BigDecimal("30.00"),
            new BigDecimal("50.00"),
            new BigDecimal("80.00"),
            new BigDecimal("120.00"),
            new BigDecimal("288.00")
    );

    private record FirstRechargeTier(int gearNo, BigDecimal minAmount, BigDecimal rewardAmount) {}
    private static final List<FirstRechargeTier> FIRST_RECHARGE_TIERS = List.of(
            new FirstRechargeTier(1, new BigDecimal("200.00"), new BigDecimal("28.00")),
            new FirstRechargeTier(2, new BigDecimal("1000.00"), new BigDecimal("88.00")),
            new FirstRechargeTier(3, new BigDecimal("5000.00"), new BigDecimal("388.00")),
            new FirstRechargeTier(4, new BigDecimal("10000.00"), new BigDecimal("888.00"))
    );

    private record TurntableSlot(int slotNo, String label, BigDecimal rewardAmount, int weight) {}
    private static final List<TurntableSlot> TURNTABLE_SLOTS = List.of(
            new TurntableSlot(1, "谢谢参与", BigDecimal.ZERO, 30),
            new TurntableSlot(2, "1元红包", new BigDecimal("1.00"), 25),
            new TurntableSlot(3, "5元红包", new BigDecimal("5.00"), 18),
            new TurntableSlot(4, "8元红包", new BigDecimal("8.00"), 12),
            new TurntableSlot(5, "18元红包", new BigDecimal("18.00"), 8),
            new TurntableSlot(6, "38元红包", new BigDecimal("38.00"), 4),
            new TurntableSlot(7, "88元红包", new BigDecimal("88.00"), 2),
            new TurntableSlot(8, "188元大奖", new BigDecimal("188.00"), 1)
    );

    private record NewUserTier(int gearNo, BigDecimal requiredBet, BigDecimal rewardAmount) {}
    private static final List<NewUserTier> NEW_USER_TIERS = List.of(
            new NewUserTier(1, new BigDecimal("500.00"), new BigDecimal("18.00")),
            new NewUserTier(2, new BigDecimal("2000.00"), new BigDecimal("58.00")),
            new NewUserTier(3, new BigDecimal("10000.00"), new BigDecimal("188.00"))
    );

    private final ActRewardClaimMapper rewardClaimMapper;
    private final ActNewUserGiftMapper newUserGiftMapper;
    private final ActChampionshipMapper championshipMapper;
    private final ActChampionshipEntryMapper championshipEntryMapper;
    private final ActTierConfigMapper tierConfigMapper;
    private final ActTurntableSlotMapper turntableSlotMapper;
    private final MallScoreAccountMapper scoreAccountMapper;
    private final MallScoreLedgerMapper scoreLedgerMapper;
    private final WalletQueryApi walletQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final MakeupCardService makeupCardService;

    private BigDecimal getCheckInMinRecharge() {
        BigDecimal minRecharge = sysConfigQueryApi.getDecimal("checkin_min_recharge", DEFAULT_CHECK_IN_MIN_RECHARGE);
        return (minRecharge == null || minRecharge.compareTo(BigDecimal.ZERO) < 0)
                ? DEFAULT_CHECK_IN_MIN_RECHARGE
                : minRecharge;
    }

    // ======================== 1. 每日签到 ========================

    public Map<String, Object> getCheckInInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String todayStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE);

        RechargeStatsDTO stats = getTodayStats(userId, today);
        List<ActRewardClaim> claims = rewardClaimMapper.selectList(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_CHECK_IN)
                        .orderByDesc(ActRewardClaim::getPeriodKey)
        );
        Set<String> claimedDates = claims.stream().map(ActRewardClaim::getPeriodKey).collect(Collectors.toSet());
        boolean claimedToday = claimedDates.contains(todayStr);

        List<BigDecimal> checkInRewards = loadCheckInRewards();
        int cycleSize = checkInRewards.size();
        int streakDays = calcStreakDays(claimedDates, today, claimedToday);
        int nextDay = claimedToday ? ((streakDays - 1) % cycleSize + 1) : (streakDays % cycleSize + 1);
        BigDecimal nextReward = checkInRewards.get(nextDay - 1);

        List<Map<String, Object>> tiers = new ArrayList<>();
        for (int i = 0; i < cycleSize; i++) {
            tiers.add(Map.of(
                    "day", i + 1,
                    "rewardAmount", checkInRewards.get(i)
            ));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("claimedToday", claimedToday);
        res.put("streakDays", streakDays);
        res.put("todayRecharge", stats.getTodayApprovedAmount());
        res.put("minRecharge", getCheckInMinRecharge());
        res.put("nextDay", nextDay);
        res.put("nextReward", nextReward);
        res.put("tiers", tiers);
        res.putAll(makeupCardService.getCardInfo(userId, today));
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimCheckIn() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String todayStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE);

        RechargeStatsDTO stats = getTodayStats(userId, today);
        BigDecimal minRecharge = getCheckInMinRecharge();
        if (stats.getTodayApprovedAmount().compareTo(minRecharge) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "今日已审核充值未满 " + minRecharge.stripTrailingZeros().toPlainString() + "，暂不可签到");
        }

        List<ActRewardClaim> claims = rewardClaimMapper.selectList(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_CHECK_IN)
        );
        Set<String> claimedDates = claims.stream().map(ActRewardClaim::getPeriodKey).collect(Collectors.toSet());
        List<BigDecimal> checkInRewards = loadCheckInRewards();
        int prevStreak = calcStreakDays(claimedDates, today, false);
        int dayNo = (prevStreak % checkInRewards.size()) + 1;
        BigDecimal rewardAmount = checkInRewards.get(dayNo - 1);

        String orderNo = ActivityNoGenerator.nextNo("CHK");
        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_CHECK_IN);
        claim.setPeriodKey(todayStr);
        claim.setGearNo(dayNo);
        claim.setRewardAmount(rewardAmount);
        claim.setRewardDesc("每日签到第" + dayNo + "天");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "今日已签到，请勿重复领取");
        }

        walletMutationApi.creditBonus(
                userId,
                "ACT_CHECK_IN",
                orderNo,
                rewardAmount,
                BigDecimal.ONE,
                "每日签到第" + dayNo + "天奖励"
        );

        return Map.of(
                "dayNo", dayNo,
                "rewardAmount", rewardAmount,
                "orderNo", orderNo
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> makeupCheckIn() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String todayStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        boolean alreadyMakeup = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_CHECK_IN_MAKEUP)
                        .eq(ActRewardClaim::getPeriodKey, todayStr)
        ) > 0;
        if (alreadyMakeup) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "今日已补签，每天最多补签 1 次");
        }

        String orderNo = ActivityNoGenerator.nextNo("MKP");
        boolean usedMakeupCard = makeupCardService.tryConsumeOneCardInCurrentTx(userId, orderNo, now);
        long scoreCost = 0L;

        if (!usedMakeupCard) {
            BigDecimal costDec = sysConfigQueryApi.getDecimal(
                    "checkin_makeup_score_cost",
                    BigDecimal.valueOf(DEFAULT_CHECKIN_MAKEUP_SCORE_COST)
            );
            scoreCost = (costDec == null || costDec.longValue() <= 0)
                    ? DEFAULT_CHECKIN_MAKEUP_SCORE_COST
                    : costDec.longValue();

            int updated = scoreAccountMapper.deductScoreIfSufficient(userId, scoreCost, now);
            if (updated == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "补签卡不足且积分不足，补签需要 1 张补签卡或 " + scoreCost + " 积分");
            }

            MallScoreAccount latestAcc = scoreAccountMapper.selectById(userId);
            MallScoreLedger ledger = new MallScoreLedger();
            ledger.setUserId(userId);
            ledger.setBizType(ACT_CHECK_IN_MAKEUP);
            ledger.setBizNo(orderNo);
            ledger.setDelta(-scoreCost);
            ledger.setScoreAfter(latestAcc != null ? latestAcc.getScore() : 0L);
            ledger.setRemark("连续签到积分补签");
            ledger.setCreateTime(now);
            scoreLedgerMapper.insert(ledger);
        }

        List<ActRewardClaim> claims = rewardClaimMapper.selectList(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_CHECK_IN)
        );
        Set<String> claimedDates = claims.stream().map(ActRewardClaim::getPeriodKey).collect(Collectors.toSet());
        List<BigDecimal> checkInRewards = loadCheckInRewards();
        int prevStreak = calcStreakDays(claimedDates, today, false);
        int dayNo = (prevStreak % checkInRewards.size()) + 1;
        BigDecimal rewardAmount = checkInRewards.get(dayNo - 1);

        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_CHECK_IN_MAKEUP);
        claim.setPeriodKey(todayStr);
        claim.setGearNo(dayNo);
        claim.setRewardAmount(rewardAmount);
        claim.setRewardDesc((usedMakeupCard ? "补签卡补签第" : "积分补签第") + dayNo + "天");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(now);
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "今日已补签，每天最多补签 1 次");
        }

        walletMutationApi.creditBonus(
                userId,
                "ACT_CHECK_IN_MAKEUP",
                orderNo,
                rewardAmount,
                BigDecimal.ONE,
                (usedMakeupCard ? "连续签到补签卡补签第" : "连续签到积分补签第") + dayNo + "天奖励"
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dayNo", dayNo);
        result.put("rewardAmount", rewardAmount);
        result.put("scoreCost", scoreCost);
        result.put("usedMakeupCard", usedMakeupCard);
        result.put("remainingMakeupCards", makeupCardService.getCardInfo(userId, today).get("makeupCards"));
        result.put("orderNo", orderNo);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimAppInstallBonus(String clientMode, String deviceFp, String claimIp) {
        Long userId = SecurityUtils.getCurrentUserId();
        // 1. 黑名单校验
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        // 2. 账号级幂等校验
        boolean alreadyClaimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_APP_INSTALL_BONUS)
                        .eq(ActRewardClaim::getPeriodKey, "ALL")
        ) > 0;
        if (alreadyClaimed) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "客户端安装见面礼已领取，请勿重复领取");
        }

        // 3. 客户端运行模式校验（缺省或 '1' 时强制校验独立客户端白名单）
        String requireClientMode = sysConfigQueryApi.getString("app_install_bonus_require_client_mode", "1");
        boolean enforceClientMode = !StringUtils.hasText(requireClientMode) || !"0".equals(requireClientMode.trim());
        String normClientMode = clientMode == null ? "" : clientMode.trim().toLowerCase(Locale.ROOT);
        if (enforceClientMode && !ALLOWED_INSTALL_CLIENT_MODES.contains(normClientMode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请在安装后的独立客户端（PWA 或 App）内领取见面礼");
        }

        // 4. 设备指纹格式校验
        String normDeviceFp = deviceFp == null ? "" : deviceFp.trim();
        if (!StringUtils.hasText(normDeviceFp) || !DEVICE_FP_PATTERN.matcher(normDeviceFp).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "设备指纹无效或缺失，请从客户端重新发起领取");
        }

        // 5. 同设备唯一性校验
        Long sameDeviceCount = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getActType, ACT_APP_INSTALL_BONUS)
                        .eq(ActRewardClaim::getDeviceFp, normDeviceFp)
        );
        if (sameDeviceCount != null && sameDeviceCount > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该设备已领取过安装见面礼，请勿重复领取");
        }

        // 6. 同 IP 限频校验（最多 3 个账号）
        String normIp = claimIp == null ? "" : claimIp.trim();
        if (normIp.length() > 64) {
            normIp = normIp.substring(0, 64);
        }
        if (StringUtils.hasText(normIp)) {
            Long sameIpCount = rewardClaimMapper.selectCount(
                    new LambdaQueryWrapper<ActRewardClaim>()
                            .eq(ActRewardClaim::getActType, ACT_APP_INSTALL_BONUS)
                            .eq(ActRewardClaim::getClaimIp, normIp)
            );
            if (sameIpCount != null && sameIpCount >= MAX_INSTALL_BONUS_PER_IP) {
                throw new BizException(ErrorCode.PARAM_ERROR, "当前网络领取次数已达上限，请联系客服核实");
            }
        }

        // 7. 可选首充门槛校验
        String requireFirstRecharge = sysConfigQueryApi.getString("app_install_bonus_require_first_recharge", "0");
        if (StringUtils.hasText(requireFirstRecharge) && "1".equals(requireFirstRecharge.trim())) {
            RechargeStatsDTO stats = getTodayStats(userId, LocalDate.now(ZoneOffset.UTC));
            BigDecimal firstAmount = stats != null ? stats.getFirstApprovedAmount() : BigDecimal.ZERO;
            if (firstAmount == null || firstAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "需完成首充审核通过后方可领取安装见面礼");
            }
        }

        // 8. 持久化并派发礼金
        BigDecimal bonus = getPositiveConfigDecimal("app_install_bonus_amount", DEFAULT_APP_INSTALL_BONUS);
        String orderNo = ActivityNoGenerator.nextNo("APP");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_APP_INSTALL_BONUS);
        claim.setPeriodKey("ALL");
        claim.setGearNo(1);
        claim.setRewardAmount(bonus);
        claim.setRewardDesc("客户端安装见面礼");
        claim.setOrderNo(orderNo);
        claim.setDeviceFp(normDeviceFp);
        claim.setClaimIp(StringUtils.hasText(normIp) ? normIp : null);
        claim.setDeviceUniqueKey(ACT_APP_INSTALL_BONUS + ":" + normDeviceFp);
        claim.setCreateTime(now);
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException e) {
            boolean accountClaimed = rewardClaimMapper.selectCount(
                    new LambdaQueryWrapper<ActRewardClaim>()
                            .eq(ActRewardClaim::getUserId, userId)
                            .eq(ActRewardClaim::getActType, ACT_APP_INSTALL_BONUS)
                            .eq(ActRewardClaim::getPeriodKey, "ALL")
            ) > 0;
            if (accountClaimed) {
                throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "客户端安装见面礼已领取，请勿重复领取");
            }
            throw new BizException(ErrorCode.PARAM_ERROR, "该设备已领取过安装见面礼，请勿重复领取");
        }

        walletMutationApi.creditBonus(userId, ACT_APP_INSTALL_BONUS, orderNo, bonus, BigDecimal.ONE, "客户端安装见面礼");
        BigDecimal balance = queryCurrentBalance(userId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("amount", bonus);
        result.put("balance", balance);
        result.put("orderNo", orderNo);
        return result;
    }

    public PageResult<Map<String, Object>> pageCheckInRecords(PageQuery query, Long userId, String memberAccount, String periodKey) {
        List<Long> matchedUserIds = null;
        if (StringUtils.hasText(memberAccount)) {
            matchedUserIds = memberQueryApi.findUserIdsByAccountLike(memberAccount.trim());
            if (matchedUserIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
            }
        }
        Page<ActRewardClaim> page = rewardClaimMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getActType, ACT_CHECK_IN)
                        .eq(userId != null, ActRewardClaim::getUserId, userId)
                        .in(matchedUserIds != null, ActRewardClaim::getUserId, matchedUserIds)
                        .eq(StringUtils.hasText(periodKey), ActRewardClaim::getPeriodKey,
                                periodKey == null ? null : periodKey.trim())
                        .orderByDesc(ActRewardClaim::getId)
        );
        return toClaimPageResult(page);
    }

    // ======================== 2. 首充礼包 ========================

    public Map<String, Object> getFirstRechargeInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        RechargeStatsDTO stats = getTodayStats(userId, LocalDate.now(ZoneOffset.UTC));
        BigDecimal firstAmount = stats.getFirstApprovedAmount();

        ActRewardClaim claimed = rewardClaimMapper.selectOne(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_FIRST_RECHARGE)
                        .eq(ActRewardClaim::getPeriodKey, "ALL")
        );

        List<FirstRechargeTier> configuredTiers = loadFirstRechargeTiers();
        FirstRechargeTier matched = matchFirstRechargeTier(firstAmount, configuredTiers);
        List<Map<String, Object>> tiers = configuredTiers.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("gearNo", t.gearNo());
            m.put("minAmount", t.minAmount());
            m.put("rewardAmount", t.rewardAmount());
            m.put("qualified", firstAmount.compareTo(t.minAmount()) >= 0);
            return m;
        }).toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("firstRechargeAmount", firstAmount);
        res.put("claimed", claimed != null);
        res.put("claimedGearNo", claimed != null ? claimed.getGearNo() : null);
        res.put("claimedAmount", claimed != null ? claimed.getRewardAmount() : BigDecimal.ZERO);
        res.put("matchedGearNo", matched != null ? matched.gearNo() : null);
        res.put("matchedReward", matched != null ? matched.rewardAmount() : BigDecimal.ZERO);
        res.put("tiers", tiers);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimFirstRecharge() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        RechargeStatsDTO stats = getTodayStats(userId, LocalDate.now(ZoneOffset.UTC));
        List<FirstRechargeTier> configuredTiers = loadFirstRechargeTiers();
        FirstRechargeTier matched = matchFirstRechargeTier(stats.getFirstApprovedAmount(), configuredTiers);
        if (matched == null) {
            BigDecimal minThreshold = configuredTiers.stream()
                    .map(FirstRechargeTier::minAmount)
                    .min(BigDecimal::compareTo)
                    .orElse(new BigDecimal("200.00"));
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "首充金额未达最低门槛 " + minThreshold.stripTrailingZeros().toPlainString());
        }

        String orderNo = ActivityNoGenerator.nextNo("FCH");
        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_FIRST_RECHARGE);
        claim.setPeriodKey("ALL");
        claim.setGearNo(matched.gearNo());
        claim.setRewardAmount(matched.rewardAmount());
        claim.setRewardDesc("首充礼包第" + matched.gearNo() + "档");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "首充礼包仅限领取一次");
        }

        walletMutationApi.creditBonus(
                userId,
                "ACT_FIRST_RECHARGE",
                orderNo,
                matched.rewardAmount(),
                BigDecimal.ONE,
                "首充礼包奖励"
        );

        return Map.of(
                "gearNo", matched.gearNo(),
                "rewardAmount", matched.rewardAmount(),
                "orderNo", orderNo
        );
    }

    // ======================== 3. 幸运大转盘 ========================

    public Map<String, Object> getTurntableInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        String todayStr = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.ISO_LOCAL_DATE);

        ActRewardClaim todayClaim = rewardClaimMapper.selectOne(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_TURNTABLE)
                        .eq(ActRewardClaim::getPeriodKey, todayStr)
        );

        List<Map<String, Object>> slots = loadTurntableSlots().stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slotNo", s.slotNo());
            m.put("label", s.label());
            m.put("rewardAmount", s.rewardAmount());
            return m;
        }).toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("spunToday", todayClaim != null);
        res.put("remainingSpins", todayClaim == null ? 1 : 0);
        res.put("todaySlotNo", todayClaim != null ? todayClaim.getGearNo() : null);
        res.put("todayReward", todayClaim != null ? todayClaim.getRewardAmount() : BigDecimal.ZERO);
        res.put("slots", slots);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> spinTurntable() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        String todayStr = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.ISO_LOCAL_DATE);
        TurntableSlot hit = drawTurntableSlot();

        String orderNo = ActivityNoGenerator.nextNo("TRN");
        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_TURNTABLE);
        claim.setPeriodKey(todayStr);
        claim.setGearNo(hit.slotNo());
        claim.setRewardAmount(hit.rewardAmount());
        claim.setRewardDesc(hit.label());
        claim.setOrderNo(orderNo);
        claim.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "今日免费抽奖次数已用完");
        }

        if (hit.rewardAmount().compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.creditBonus(
                    userId,
                    "ACT_TURNTABLE",
                    orderNo,
                    hit.rewardAmount(),
                    BigDecimal.ONE,
                    "幸运大转盘奖励：" + hit.label()
            );
        }

        return Map.of(
                "slotNo", hit.slotNo(),
                "label", hit.label(),
                "rewardAmount", hit.rewardAmount(),
                "orderNo", orderNo
        );
    }

    // ======================== 4. 新会员礼包 ========================

    public Map<String, Object> listNewUserGifts() {
        Long userId = SecurityUtils.getCurrentUserId();
        BigDecimal totalValidBet = gameStatsQueryApi.getTotalValidBet(userId);
        if (totalValidBet == null) {
            totalValidBet = BigDecimal.ZERO;
        }

        List<ActNewUserGift> existing = newUserGiftMapper.selectList(
                new LambdaQueryWrapper<ActNewUserGift>().eq(ActNewUserGift::getUserId, userId)
        );
        Map<Integer, ActNewUserGift> byGear = existing.stream()
                .collect(Collectors.toMap(ActNewUserGift::getGearNo, g -> g));

        List<Map<String, Object>> items = new ArrayList<>();
        for (NewUserTier tier : loadNewUserTiers()) {
            ActNewUserGift record = byGear.get(tier.gearNo());
            int status;
            if (record != null) {
                status = record.getStatus();
            } else if (totalValidBet.compareTo(tier.requiredBet()) >= 0) {
                status = 0; // 可申请
            } else {
                status = 1; // 未达标
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", record != null ? record.getId() : null);
            item.put("gearNo", tier.gearNo());
            item.put("requiredBet", tier.requiredBet());
            item.put("rewardAmount", tier.rewardAmount());
            item.put("status", status);
            item.put("remark", record != null ? record.getRemark() : "");
            items.add(item);
        }

        return Map.of(
                "totalValidBet", totalValidBet,
                "items", items
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> applyNewUserGift(NewUserApplyReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        if (req == null || req.getGearNo() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "礼包档位不能为空");
        }
        NewUserTier tier = loadNewUserTiers().stream()
                .filter(t -> t.gearNo() == req.getGearNo())
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.PARAM_ERROR, "无效的新会员礼包档位"));

        BigDecimal totalValidBet = gameStatsQueryApi.getTotalValidBet(userId);
        if (totalValidBet == null || totalValidBet.compareTo(tier.requiredBet()) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "累计有效投注未达标，需满 " + tier.requiredBet());
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ActNewUserGift gift = new ActNewUserGift();
        gift.setUserId(userId);
        gift.setGearNo(tier.gearNo());
        gift.setRequiredBet(tier.requiredBet());
        gift.setRewardAmount(tier.rewardAmount());
        gift.setStatus(2); // 审核中
        gift.setRemark("");
        gift.setCreateTime(now);
        gift.setUpdateTime(now);
        try {
            newUserGiftMapper.insert(gift);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "该档位已申请，请勿重复提交");
        }

        return Map.of(
                "id", gift.getId(),
                "gearNo", gift.getGearNo(),
                "status", gift.getStatus()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimNewUserGift(NewUserClaimReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        if (req == null || (req.getId() == null && req.getGearNo() == null)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "缺少礼包 ID 或档位");
        }

        ActNewUserGift gift;
        if (req.getId() != null) {
            gift = newUserGiftMapper.selectById(req.getId());
        } else {
            gift = newUserGiftMapper.selectOne(
                    new LambdaQueryWrapper<ActNewUserGift>()
                            .eq(ActNewUserGift::getUserId, userId)
                            .eq(ActNewUserGift::getGearNo, req.getGearNo())
            );
        }
        if (gift == null || !gift.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "礼包申请记录不存在");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int updated = newUserGiftMapper.claimIfApproved(gift.getId(), userId, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "当前状态不可领取");
        }

        String orderNo = "NUG-" + gift.getId();
        walletMutationApi.creditBonus(
                userId,
                "ACT_NEW_USER_GIFT",
                orderNo,
                gift.getRewardAmount(),
                BigDecimal.ONE,
                "新会员礼包第" + gift.getGearNo() + "档奖励"
        );

        return Map.of(
                "id", gift.getId(),
                "rewardAmount", gift.getRewardAmount(),
                "orderNo", orderNo
        );
    }

    public PageResult<Map<String, Object>> pageNewUserRecords(PageQuery query, Integer status, Long userId) {
        Page<ActNewUserGift> page = newUserGiftMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<ActNewUserGift>()
                        .eq(status != null, ActNewUserGift::getStatus, status)
                        .eq(userId != null, ActNewUserGift::getUserId, userId)
                        .orderByDesc(ActNewUserGift::getId)
        );
        List<ActNewUserGift> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(
                records.stream().map(ActNewUserGift::getUserId).toList()
        );
        List<Map<String, Object>> list = records.stream().map(g -> {
            MemberBriefDTO m = memberMap.get(g.getUserId());
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", g.getId());
            map.put("userId", g.getUserId());
            map.put("memberAccount", m != null ? m.getAccount() : null);
            map.put("gearNo", g.getGearNo());
            map.put("requiredBet", g.getRequiredBet());
            map.put("rewardAmount", g.getRewardAmount());
            map.put("status", g.getStatus());
            map.put("auditBy", g.getAuditBy());
            map.put("auditTime", g.getAuditTime());
            map.put("remark", g.getRemark());
            map.put("createTime", g.getCreateTime());
            return map;
        }).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public void passNewUserGift(Long id, AuditRemarkReq req) {
        auditNewUserGift(id, 3, req != null && req.getRemark() != null ? req.getRemark().trim() : "审核通过");
    }

    @Transactional(rollbackFor = Exception.class)
    public void rejectNewUserGift(Long id, AuditRemarkReq req) {
        auditNewUserGift(id, 4, req != null && req.getRemark() != null ? req.getRemark().trim() : "审核拒绝");
    }

    private void auditNewUserGift(Long id, int targetStatus, String remark) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String admin = SecurityUtils.getCurrentAccount();
        int updated = newUserGiftMapper.auditIfPending(id, targetStatus, admin, remark, now);
        if (updated != 1) {
            if (newUserGiftMapper.selectById(id) == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "新会员礼包申请不存在");
            }
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该申请已审核，请勿重复操作");
        }
    }

    // ======================== 5. 锦标赛 ========================

    private static final String DEFAULT_REWARD_TIERS_JSON =
            "[{\"rankFrom\":1,\"rankTo\":1,\"ratio\":0.50},{\"rankFrom\":2,\"rankTo\":2,\"ratio\":0.30},{\"rankFrom\":3,\"rankTo\":3,\"ratio\":0.20}]";
    private static final List<String> VIRTUAL_BOT_ACCOUNTS = List.of("vi***82", "ka***19", "lu***05", "ze***64", "ha***37");
    private static final List<BigDecimal> VIRTUAL_BOT_SCORES = List.of(
            new BigDecimal("380.00"),
            new BigDecimal("260.00"),
            new BigDecimal("180.00"),
            new BigDecimal("120.00"),
            new BigDecimal("60.00")
    );

    public List<Map<String, Object>> listH5Championships() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<ActChampionship> list = championshipMapper.selectList(
                new LambdaQueryWrapper<ActChampionship>().orderByDesc(ActChampionship::getId)
        );
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        List<ActChampionshipEntry> myEntries = championshipEntryMapper.selectList(
                new LambdaQueryWrapper<ActChampionshipEntry>().eq(ActChampionshipEntry::getUserId, userId)
        );
        Map<Long, ActChampionshipEntry> entryMap = myEntries.stream()
                .collect(Collectors.toMap(ActChampionshipEntry::getChampionshipId, e -> e));

        return list.stream().map(c -> {
            ActChampionshipEntry my = entryMap.get(c.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("title", c.getTitle());
            m.put("startTime", c.getStartTime());
            m.put("endTime", c.getEndTime());
            m.put("prizePool", c.getPrizePool());
            m.put("status", c.getStatus());
            m.put("rewardTiersJson", resolveRewardTiersJson(c.getRewardTiersJson()));
            m.put("fillVirtualBots", c.getFillVirtualBots() != null ? c.getFillVirtualBots() : 1);
            m.put("joined", my != null);
            m.put("myBetAmount", my != null ? my.getBetAmount() : BigDecimal.ZERO);
            return m;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void applyChampionship(Long championshipId) {
        Long userId = SecurityUtils.getCurrentUserId();
        ActChampionship champ = championshipMapper.selectById(championshipId);
        if (champ == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "锦标赛不存在");
        }
        if (champ.getStatus() == null || champ.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "锦标赛已结束，不可报名");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ActChampionshipEntry entry = new ActChampionshipEntry();
        entry.setChampionshipId(championshipId);
        entry.setUserId(userId);
        entry.setBetAmount(BigDecimal.ZERO);
        entry.setCreateTime(now);
        entry.setUpdateTime(now);
        try {
            championshipEntryMapper.insert(entry);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "已报名该锦标赛，请勿重复报名");
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getChampionshipRanks(Long championshipId) {
        return (List<Map<String, Object>>) getChampionshipDetail(championshipId).get("ranks");
    }

    public Map<String, Object> getChampionshipDetail(Long championshipId) {
        ActChampionship champ = championshipMapper.selectById(championshipId);
        if (champ == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "锦标赛不存在");
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        int fillVirtualBots = champ.getFillVirtualBots() != null ? champ.getFillVirtualBots() : 1;
        String rewardTiersJson = resolveRewardTiersJson(champ.getRewardTiersJson());

        List<ActChampionshipEntry> entries = championshipEntryMapper.selectList(
                new LambdaQueryWrapper<ActChampionshipEntry>()
                        .eq(ActChampionshipEntry::getChampionshipId, championshipId)
                        .orderByDesc(ActChampionshipEntry::getBetAmount)
                        .orderByAsc(ActChampionshipEntry::getId)
        );
        Map<Long, MemberBriefDTO> memberMap = entries.isEmpty()
                ? Collections.emptyMap()
                : memberQueryApi.batchGetMembers(entries.stream().map(ActChampionshipEntry::getUserId).toList());

        List<Map<String, Object>> combined = new ArrayList<>();
        for (ActChampionshipEntry e : entries) {
            MemberBriefDTO m = memberMap.get(e.getUserId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", e.getUserId());
            row.put("memberAccount", m != null ? m.getAccount() : "用户" + e.getUserId());
            row.put("betAmount", e.getBetAmount() != null ? e.getBetAmount() : BigDecimal.ZERO);
            row.put("isBot", false);
            combined.add(row);
        }

        if (fillVirtualBots == 1 && combined.size() < 5) {
            int need = 5 - combined.size();
            for (int i = 0; i < need; i++) {
                Map<String, Object> botRow = new LinkedHashMap<>();
                botRow.put("userId", null);
                botRow.put("memberAccount", VIRTUAL_BOT_ACCOUNTS.get(i));
                botRow.put("betAmount", VIRTUAL_BOT_SCORES.get(i));
                botRow.put("isBot", true);
                combined.add(botRow);
            }
        }

        combined.sort((a, b) -> {
            BigDecimal scoreA = (BigDecimal) a.get("betAmount");
            BigDecimal scoreB = (BigDecimal) b.get("betAmount");
            int cmp = scoreB.compareTo(scoreA);
            if (cmp != 0) {
                return cmp;
            }
            boolean botA = Boolean.TRUE.equals(a.get("isBot"));
            boolean botB = Boolean.TRUE.equals(b.get("isBot"));
            return Boolean.compare(botA, botB);
        });

        Integer myRank = null;
        BigDecimal myScore = BigDecimal.ZERO;
        BigDecimal gapToPrev = null;

        for (int i = 0; i < combined.size(); i++) {
            Map<String, Object> row = combined.get(i);
            int rank = i + 1;
            row.put("rank", rank);
            if (!Boolean.TRUE.equals(row.get("isBot")) && currentUserId.equals(row.get("userId"))) {
                myRank = rank;
                myScore = (BigDecimal) row.get("betAmount");
                if (i > 0) {
                    BigDecimal prevScore = (BigDecimal) combined.get(i - 1).get("betAmount");
                    gapToPrev = prevScore.subtract(myScore).max(BigDecimal.ZERO);
                } else {
                    gapToPrev = BigDecimal.ZERO;
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ranks", combined);
        result.put("myRank", myRank);
        result.put("myScore", myScore);
        result.put("gapToPrev", gapToPrev);
        result.put("rewardTiersJson", rewardTiersJson);
        result.put("fillVirtualBots", fillVirtualBots);
        return result;
    }

    public PageResult<ChampionshipVO> pageAdminChampionships(PageQuery query, String title, Integer status) {
        Page<ActChampionship> page = championshipMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<ActChampionship>()
                        .like(StringUtils.hasText(title), ActChampionship::getTitle,
                                title == null ? null : title.trim())
                        .eq(status != null, ActChampionship::getStatus, status)
                        .orderByDesc(ActChampionship::getId)
        );
        List<ChampionshipVO> vos = page.getRecords().stream().map(this::toChampionshipVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public ChampionshipVO createChampionship(ChampionshipCreateReq req) {
        ActChampionship champ = new ActChampionship();
        champ.setTitle(req.getTitle().trim());
        champ.setStartTime(req.getStartTime());
        champ.setEndTime(req.getEndTime());
        champ.setPrizePool(req.getPrizePool());
        champ.setStatus(1);
        champ.setRewardTiersJson(resolveRewardTiersJson(req.getRewardTiersJson()));
        champ.setFillVirtualBots(req.getFillVirtualBots() != null && req.getFillVirtualBots() == 0 ? 0 : 1);
        champ.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        championshipMapper.insert(champ);
        return toChampionshipVO(champ);
    }

    private ChampionshipVO toChampionshipVO(ActChampionship c) {
        ChampionshipVO vo = new ChampionshipVO();
        vo.setId(c.getId());
        vo.setTitle(c.getTitle());
        vo.setStartTime(c.getStartTime());
        vo.setEndTime(c.getEndTime());
        vo.setPrizePool(c.getPrizePool());
        vo.setStatus(c.getStatus());
        vo.setRewardTiersJson(resolveRewardTiersJson(c.getRewardTiersJson()));
        vo.setFillVirtualBots(c.getFillVirtualBots() != null ? c.getFillVirtualBots() : 1);
        vo.setCreateTime(c.getCreateTime());
        return vo;
    }

    private String resolveRewardTiersJson(String raw) {
        return StringUtils.hasText(raw) ? raw.trim() : DEFAULT_REWARD_TIERS_JSON;
    }

    // ======================== Helpers ========================

    private RechargeStatsDTO getTodayStats(Long userId, LocalDate today) {
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = today.atTime(LocalTime.MAX);
        return walletQueryApi.getApprovedRechargeStats(userId, dayStart, dayEnd);
    }

    private int calcStreakDays(Set<String> claimedDates, LocalDate today, boolean claimedToday) {
        int streak = 0;
        LocalDate cursor = claimedToday ? today : today.minusDays(1);
        while (claimedDates.contains(cursor.format(DateTimeFormatter.ISO_LOCAL_DATE))) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private List<BigDecimal> loadCheckInRewards() {
        List<ActTierConfig> list = tierConfigMapper.selectList(
                new LambdaQueryWrapper<ActTierConfig>()
                        .eq(ActTierConfig::getActCode, ACT_CHECK_IN)
                        .eq(ActTierConfig::getStatus, 1)
                        .orderByAsc(ActTierConfig::getTierNo)
        );
        if (list.isEmpty()) {
            return CHECK_IN_REWARDS;
        }
        return list.stream().map(ActTierConfig::getRewardAmount).toList();
    }

    private List<FirstRechargeTier> loadFirstRechargeTiers() {
        List<ActTierConfig> list = tierConfigMapper.selectList(
                new LambdaQueryWrapper<ActTierConfig>()
                        .eq(ActTierConfig::getActCode, ACT_FIRST_RECHARGE)
                        .eq(ActTierConfig::getStatus, 1)
                        .orderByAsc(ActTierConfig::getThresholdAmount)
                        .orderByAsc(ActTierConfig::getTierNo)
        );
        if (list.isEmpty()) {
            return FIRST_RECHARGE_TIERS;
        }
        return list.stream()
                .map(c -> new FirstRechargeTier(c.getTierNo(), c.getThresholdAmount(), c.getRewardAmount()))
                .toList();
    }

    private List<NewUserTier> loadNewUserTiers() {
        List<ActTierConfig> list = tierConfigMapper.selectList(
                new LambdaQueryWrapper<ActTierConfig>()
                        .eq(ActTierConfig::getActCode, ACT_NEW_USER)
                        .eq(ActTierConfig::getStatus, 1)
                        .orderByAsc(ActTierConfig::getTierNo)
        );
        if (list.isEmpty()) {
            return NEW_USER_TIERS;
        }
        return list.stream()
                .map(c -> new NewUserTier(c.getTierNo(), c.getThresholdAmount(), c.getRewardAmount()))
                .toList();
    }

    private List<TurntableSlot> loadTurntableSlots() {
        List<ActTurntableSlot> list = turntableSlotMapper.selectList(
                new LambdaQueryWrapper<ActTurntableSlot>()
                        .eq(ActTurntableSlot::getStatus, 1)
                        .orderByAsc(ActTurntableSlot::getSlotNo)
        );
        if (list.isEmpty()) {
            return TURNTABLE_SLOTS;
        }
        return list.stream()
                .map(s -> new TurntableSlot(s.getSlotNo(), s.getLabel(), s.getRewardAmount(), s.getWeight()))
                .toList();
    }

    private FirstRechargeTier matchFirstRechargeTier(BigDecimal firstAmount, List<FirstRechargeTier> tiers) {
        if (firstAmount == null) {
            return null;
        }
        FirstRechargeTier matched = null;
        for (FirstRechargeTier tier : tiers) {
            if (firstAmount.compareTo(tier.minAmount()) >= 0) {
                matched = tier;
            }
        }
        return matched;
    }

    private TurntableSlot drawTurntableSlot() {
        List<TurntableSlot> candidates = loadTurntableSlots().stream()
                .filter(s -> s.weight() > 0)
                .toList();
        int totalWeight = candidates.stream().mapToInt(TurntableSlot::weight).sum();
        if (totalWeight <= 0) {
            candidates = TURNTABLE_SLOTS;
            totalWeight = candidates.stream().mapToInt(TurntableSlot::weight).sum();
        }
        int roll = ThreadLocalRandom.current().nextInt(totalWeight);
        int acc = 0;
        for (TurntableSlot slot : candidates) {
            acc += slot.weight();
            if (roll < acc) {
                return slot;
            }
        }
        return candidates.get(0);
    }

    private PageResult<Map<String, Object>> toClaimPageResult(Page<ActRewardClaim> page) {
        List<ActRewardClaim> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(
                records.stream().map(ActRewardClaim::getUserId).toList()
        );
        List<Map<String, Object>> list = records.stream().map(c -> {
            MemberBriefDTO m = memberMap.get(c.getUserId());
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", c.getId());
            map.put("userId", c.getUserId());
            map.put("memberAccount", m != null ? m.getAccount() : null);
            map.put("actType", c.getActType());
            map.put("periodKey", c.getPeriodKey());
            map.put("gearNo", c.getGearNo());
            map.put("rewardAmount", c.getRewardAmount());
            map.put("rewardDesc", c.getRewardDesc());
            map.put("orderNo", c.getOrderNo());
            map.put("createTime", c.getCreateTime());
            return map;
        }).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    // ======================== 6. 绑卡送礼与老会员回归 ========================

    public Map<String, Object> getSpecialBonuses() {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        boolean hasBankCard = memberQueryApi.hasBankCard(userId);
        boolean bindClaimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_BIND_CARD)
                        .eq(ActRewardClaim::getPeriodKey, "ALL")
        ) > 0;
        BigDecimal bindBonus = getPositiveConfigDecimal("bind_card_bonus", DEFAULT_BIND_CARD_BONUS);

        int requiredDays = getReturnRequiredDays();
        LocalDateTime createTime = memberQueryApi.getMemberCreateTime(userId);
        boolean returnTimeQualified = createTime != null && !createTime.isAfter(now.minusDays(requiredDays));
        String periodKey = YearMonth.from(now).toString();
        boolean returnClaimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_OLD_MEMBER_RETURN)
                        .eq(ActRewardClaim::getPeriodKey, periodKey)
        ) > 0;
        BigDecimal returnBonus = getPositiveConfigDecimal("old_member_return_bonus", DEFAULT_RETURN_BONUS);

        Map<String, Object> bindCardMap = new LinkedHashMap<>();
        bindCardMap.put("eligible", hasBankCard && !bindClaimed);
        bindCardMap.put("claimed", bindClaimed);
        bindCardMap.put("amount", bindBonus);
        bindCardMap.put("hasBankCard", hasBankCard);

        Map<String, Object> returnBonusMap = new LinkedHashMap<>();
        returnBonusMap.put("eligible", returnTimeQualified && !returnClaimed);
        returnBonusMap.put("claimed", returnClaimed);
        returnBonusMap.put("amount", returnBonus);
        returnBonusMap.put("requiredInactiveDays", requiredDays);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bindCard", bindCardMap);
        result.put("returnBonus", returnBonusMap);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimBindCardBonus() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        if (!memberQueryApi.hasBankCard(userId)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先绑定提现账户后再领取绑卡礼金");
        }
        boolean alreadyClaimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_BIND_CARD)
                        .eq(ActRewardClaim::getPeriodKey, "ALL")
        ) > 0;
        if (alreadyClaimed) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "绑卡礼金已领取，请勿重复领取");
        }

        BigDecimal bonus = getPositiveConfigDecimal("bind_card_bonus", DEFAULT_BIND_CARD_BONUS);
        String orderNo = ActivityNoGenerator.nextNo("BND");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_BIND_CARD);
        claim.setPeriodKey("ALL");
        claim.setGearNo(1);
        claim.setRewardAmount(bonus);
        claim.setRewardDesc("首次绑卡送礼");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(now);
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "绑卡礼金已领取，请勿重复领取");
        }

        walletMutationApi.creditBonus(userId, "BIND_CARD_BONUS", orderNo, bonus, BigDecimal.ONE, "绑卡送礼奖励");
        BigDecimal balance = queryCurrentBalance(userId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("amount", bonus);
        result.put("balance", balance);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimReturnBonus() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int requiredDays = getReturnRequiredDays();
        LocalDateTime createTime = memberQueryApi.getMemberCreateTime(userId);
        if (createTime == null || createTime.isAfter(now.minusDays(requiredDays))) {
            throw new BizException(ErrorCode.BIZ_ERROR, "暂不满足老会员回归领取条件（需注册满 " + requiredDays + " 天）");
        }

        String periodKey = YearMonth.from(now).toString();
        boolean alreadyClaimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_OLD_MEMBER_RETURN)
                        .eq(ActRewardClaim::getPeriodKey, periodKey)
        ) > 0;
        if (alreadyClaimed) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "本期老会员回归礼金已领取，请勿重复领取");
        }

        BigDecimal bonus = getPositiveConfigDecimal("old_member_return_bonus", DEFAULT_RETURN_BONUS);
        String orderNo = ActivityNoGenerator.nextNo("RET");

        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_OLD_MEMBER_RETURN);
        claim.setPeriodKey(periodKey);
        claim.setGearNo(1);
        claim.setRewardAmount(bonus);
        claim.setRewardDesc("老会员回归礼金");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(now);
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "本期老会员回归礼金已领取，请勿重复领取");
        }

        walletMutationApi.creditBonus(userId, "OLD_MEMBER_RETURN", orderNo, bonus, BigDecimal.ONE, "老会员回归礼金");
        BigDecimal balance = queryCurrentBalance(userId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("amount", bonus);
        result.put("balance", balance);
        return result;
    }

    private BigDecimal getPositiveConfigDecimal(String key, BigDecimal defaultVal) {
        BigDecimal val = sysConfigQueryApi.getDecimal(key, defaultVal);
        return (val == null || val.compareTo(BigDecimal.ZERO) <= 0) ? defaultVal : val;
    }

    private int getReturnRequiredDays() {
        BigDecimal val = sysConfigQueryApi.getDecimal("old_member_return_days", new BigDecimal(DEFAULT_RETURN_DAYS));
        if (val == null || val.intValue() <= 0) {
            return DEFAULT_RETURN_DAYS;
        }
        return val.intValue();
    }

    private BigDecimal queryCurrentBalance(Long userId) {
        var snapshot = walletQueryApi.batchGetWallets(List.of(userId)).get(userId);
        return snapshot != null && snapshot.getBalance() != null ? snapshot.getBalance() : BigDecimal.ZERO;
    }
}
