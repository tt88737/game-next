package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.ActInvitationTierSaveReq;
import com.gamenext.activity.dto.ActRedepositTierSaveReq;
import com.gamenext.activity.entity.ActInvitationTier;
import com.gamenext.activity.entity.ActPiggyBank;
import com.gamenext.activity.entity.ActRedepositTier;
import com.gamenext.activity.entity.ActRewardClaim;
import com.gamenext.activity.mapper.ActInvitationTierMapper;
import com.gamenext.activity.mapper.ActPiggyBankMapper;
import com.gamenext.activity.mapper.ActRedepositTierMapper;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.RechargeStatsDTO;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.UserAmountDTO;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class Marketing1to1Service {

    public static final String ACT_INVITATION_BONUS = "INVITATION_BONUS";
    public static final String ACT_DAILY_RANK = "DAILY_RANK";
    public static final String ACT_PIGGY_BANK = "PIGGY_BANK";
    public static final String ACT_REDEPOSIT_BONUS = "REDEPOSIT_BONUS";

    private static final BigDecimal DEFAULT_PIGGY_RATE = new BigDecimal("0.005");
    private static final BigDecimal DEFAULT_PIGGY_MIN_CLAIM = new BigDecimal("10.00");
    private static final BigDecimal DEFAULT_TOP1_BONUS = new BigDecimal("188.00");
    private static final BigDecimal DEFAULT_TOP2_BONUS = new BigDecimal("88.00");
    private static final BigDecimal DEFAULT_TOP3_BONUS = new BigDecimal("38.00");

    private final ActInvitationTierMapper invitationTierMapper;
    private final ActPiggyBankMapper piggyBankMapper;
    private final ActRedepositTierMapper redepositTierMapper;
    private final ActRewardClaimMapper rewardClaimMapper;
    private final MemberQueryApi memberQueryApi;
    private final WalletQueryApi walletQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;

    // ===================== 1. 邀请有效充值阶梯 =====================

    public Map<String, Object> getInvitationBonusInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Long> subIds = memberQueryApi.listDirectSubordinateIds(userId);
        Map<Long, BigDecimal> subRechargeMap = subIds.isEmpty()
                ? Collections.emptyMap()
                : walletQueryApi.batchSumApprovedRecharge(subIds);

        List<ActInvitationTier> tiers = invitationTierMapper.selectList(
                new LambdaQueryWrapper<ActInvitationTier>()
                        .eq(ActInvitationTier::getStatus, 1)
                        .orderByAsc(ActInvitationTier::getInvitedCount)
                        .orderByAsc(ActInvitationTier::getId)
        );
        Set<String> claimedKeys = loadClaimedPeriodKeys(userId, ACT_INVITATION_BONUS);

        List<Map<String, Object>> tierVos = new ArrayList<>();
        int defaultQualifiedCount = 0;
        for (int i = 0; i < tiers.size(); i++) {
            ActInvitationTier tier = tiers.get(i);
            int qualified = countQualifiedSubordinates(subIds, subRechargeMap, tier.getMinRechargeAmount());
            if (i == 0) {
                defaultQualifiedCount = qualified;
            }
            boolean claimed = claimedKeys.contains("TIER_" + tier.getId());
            boolean eligible = !claimed && qualified >= tier.getInvitedCount();

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", tier.getId());
            item.put("invitedCount", tier.getInvitedCount());
            item.put("minRechargeAmount", tier.getMinRechargeAmount());
            item.put("rewardAmount", tier.getRewardAmount());
            item.put("qualifiedCount", qualified);
            item.put("claimed", claimed);
            item.put("eligible", eligible);
            tierVos.add(item);
        }

        if (tiers.isEmpty()) {
            defaultQualifiedCount = countQualifiedSubordinates(subIds, subRechargeMap, new BigDecimal("100.00"));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("totalInvitedCount", subIds.size());
        res.put("qualifiedCount", defaultQualifiedCount);
        res.put("tiers", tierVos);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimInvitationBonus(Long tierId) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "当前账号已被限制参与活动");

        ActInvitationTier tier = invitationTierMapper.selectById(tierId);
        if (tier == null || tier.getStatus() == null || tier.getStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "邀请阶梯档位不存在或已停用");
        }

        List<Long> subIds = memberQueryApi.listDirectSubordinateIds(userId);
        Map<Long, BigDecimal> subRechargeMap = subIds.isEmpty()
                ? Collections.emptyMap()
                : walletQueryApi.batchSumApprovedRecharge(subIds);
        int qualified = countQualifiedSubordinates(subIds, subRechargeMap, tier.getMinRechargeAmount());
        if (qualified < tier.getInvitedCount()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "有效充值下级人数不足，暂不可领取");
        }

        String periodKey = "TIER_" + tierId;
        String orderNo = ActivityNoGenerator.nextNo("INV");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        insertClaimOrThrow(userId, ACT_INVITATION_BONUS, periodKey, tierId.intValue(),
                tier.getRewardAmount(), "邀请" + tier.getInvitedCount() + "人阶梯奖金", orderNo, now,
                "已领取该档位邀请奖励");

        walletMutationApi.creditBonus(userId, ACT_INVITATION_BONUS, orderNo,
                tier.getRewardAmount(), BigDecimal.ONE, "邀请阶梯奖金");

        return Map.of("orderNo", orderNo, "rewardAmount", tier.getRewardAmount());
    }

    private int countQualifiedSubordinates(List<Long> subIds, Map<Long, BigDecimal> rechargeMap, BigDecimal minAmount) {
        BigDecimal threshold = minAmount == null ? BigDecimal.ZERO : minAmount;
        int count = 0;
        for (Long subId : subIds) {
            BigDecimal sum = rechargeMap.getOrDefault(subId, BigDecimal.ZERO);
            if (sum.compareTo(threshold) >= 0) {
                count++;
            }
        }
        return count;
    }

    // ===================== 2. 每日流水榜 =====================

    public Map<String, Object> getDailyRankInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate yesterday = today.minusDays(1);

        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDateTime yesterdayStart = yesterday.atStartOfDay();

        BigDecimal top1Bonus = getPositiveConfig("daily_rank_top1_bonus", DEFAULT_TOP1_BONUS);
        BigDecimal top2Bonus = getPositiveConfig("daily_rank_top2_bonus", DEFAULT_TOP2_BONUS);
        BigDecimal top3Bonus = getPositiveConfig("daily_rank_top3_bonus", DEFAULT_TOP3_BONUS);

        List<UserAmountDTO> todayRaw = gameStatsQueryApi.listValidBetRankingBetween(todayStart, tomorrowStart, 10);
        List<UserAmountDTO> yesterdayRaw = gameStatsQueryApi.listValidBetRankingBetween(yesterdayStart, todayStart, 10);

        Set<Long> allRankUserIds = new HashSet<>();
        todayRaw.forEach(r -> allRankUserIds.add(r.getUserId()));
        yesterdayRaw.forEach(r -> allRankUserIds.add(r.getUserId()));
        Map<Long, MemberBriefDTO> memberMap = allRankUserIds.isEmpty()
                ? Collections.emptyMap()
                : memberQueryApi.batchGetMembers(allRankUserIds);

        List<Map<String, Object>> todayRanks = buildRankList(todayRaw, memberMap, top1Bonus, top2Bonus, top3Bonus);
        List<Map<String, Object>> yesterdayRanks = buildRankList(yesterdayRaw, memberMap, top1Bonus, top2Bonus, top3Bonus);

        Integer myTodayRank = findMyRank(todayRaw, userId);
        Integer myYesterdayRank = findMyRank(yesterdayRaw, userId);
        BigDecimal myTodayBet = safeAmount(gameStatsQueryApi.getValidBetBetween(userId, todayStart, tomorrowStart));
        BigDecimal myYesterdayBet = safeAmount(gameStatsQueryApi.getValidBetBetween(userId, yesterdayStart, todayStart));

        BigDecimal yesterdayBonus = resolveRankBonus(myYesterdayRank, top1Bonus, top2Bonus, top3Bonus);
        boolean yesterdayClaimed = loadClaimedPeriodKeys(userId, ACT_DAILY_RANK).contains(yesterday.toString());
        boolean canClaimYesterday = yesterdayBonus.compareTo(BigDecimal.ZERO) > 0 && !yesterdayClaimed;

        Map<String, Object> bonuses = new LinkedHashMap<>();
        bonuses.put("top1", top1Bonus);
        bonuses.put("top2", top2Bonus);
        bonuses.put("top3", top3Bonus);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("todayRanks", todayRanks);
        res.put("yesterdayRanks", yesterdayRanks);
        res.put("myTodayBet", myTodayBet);
        res.put("myTodayRank", myTodayRank);
        res.put("myYesterdayBet", myYesterdayBet);
        res.put("myYesterdayRank", myYesterdayRank);
        res.put("yesterdayBonus", yesterdayBonus);
        res.put("yesterdayClaimed", yesterdayClaimed);
        res.put("canClaimYesterday", canClaimYesterday);
        res.put("bonuses", bonuses);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimDailyRank() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "当前账号已被限制参与活动");

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate yesterday = today.minusDays(1);
        List<UserAmountDTO> yesterdayTop = gameStatsQueryApi.listValidBetRankingBetween(
                yesterday.atStartOfDay(), today.atStartOfDay(), 3);

        Integer myRank = findMyRank(yesterdayTop, userId);
        BigDecimal top1Bonus = getPositiveConfig("daily_rank_top1_bonus", DEFAULT_TOP1_BONUS);
        BigDecimal top2Bonus = getPositiveConfig("daily_rank_top2_bonus", DEFAULT_TOP2_BONUS);
        BigDecimal top3Bonus = getPositiveConfig("daily_rank_top3_bonus", DEFAULT_TOP3_BONUS);
        BigDecimal bonus = resolveRankBonus(myRank, top1Bonus, top2Bonus, top3Bonus);

        if (myRank == null || bonus.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未进入昨日流水榜前三名，暂无可领取奖励");
        }

        String orderNo = ActivityNoGenerator.nextNo("RNK");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        insertClaimOrThrow(userId, ACT_DAILY_RANK, yesterday.toString(), myRank,
                bonus, "每日流水榜第" + myRank + "名奖励", orderNo, now,
                "昨日流水榜奖励已领取");

        walletMutationApi.creditBonus(userId, ACT_DAILY_RANK, orderNo,
                bonus, BigDecimal.ONE, "每日流水榜第" + myRank + "名奖励");

        return Map.of("orderNo", orderNo, "rank", myRank, "rewardAmount", bonus);
    }

    private List<Map<String, Object>> buildRankList(List<UserAmountDTO> rows,
                                                    Map<Long, MemberBriefDTO> memberMap,
                                                    BigDecimal top1, BigDecimal top2, BigDecimal top3) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            int rank = i + 1;
            UserAmountDTO row = rows.get(i);
            MemberBriefDTO m = memberMap.get(row.getUserId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("rank", rank);
            item.put("userId", row.getUserId());
            item.put("account", maskAccount(m != null ? m.getAccount() : "user" + row.getUserId()));
            item.put("validBet", safeAmount(row.getTotalAmount()));
            item.put("bonusAmount", resolveRankBonus(rank, top1, top2, top3));
            list.add(item);
        }
        return list;
    }

    private Integer findMyRank(List<UserAmountDTO> rows, Long userId) {
        for (int i = 0; i < rows.size(); i++) {
            if (Objects.equals(rows.get(i).getUserId(), userId)) {
                return i + 1;
            }
        }
        return null;
    }

    private BigDecimal resolveRankBonus(Integer rank, BigDecimal top1, BigDecimal top2, BigDecimal top3) {
        if (rank == null) {
            return BigDecimal.ZERO;
        }
        return switch (rank) {
            case 1 -> top1;
            case 2 -> top2;
            case 3 -> top3;
            default -> BigDecimal.ZERO;
        };
    }

    private String maskAccount(String account) {
        if (account == null || account.isEmpty()) {
            return "***";
        }
        if (account.length() <= 2) {
            return account.charAt(0) + "*";
        }
        if (account.length() <= 4) {
            return account.charAt(0) + "**" + account.charAt(account.length() - 1);
        }
        return account.substring(0, 2) + "***" + account.substring(account.length() - 2);
    }

    // ===================== 3. 存钱罐 =====================

    public Map<String, Object> getPiggyBankInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        BigDecimal rate = getPositiveConfig("piggy_bank_rate", DEFAULT_PIGGY_RATE);
        BigDecimal minClaim = getPositiveConfig("piggy_bank_min_claim", DEFAULT_PIGGY_MIN_CLAIM);

        ActPiggyBank piggy = piggyBankMapper.selectOne(
                new LambdaQueryWrapper<ActPiggyBank>().eq(ActPiggyBank::getUserId, userId)
        );
        BigDecimal savedAmount = piggy != null && piggy.getSavedAmount() != null ? piggy.getSavedAmount() : BigDecimal.ZERO;
        BigDecimal totalClaimed = piggy != null && piggy.getTotalClaimed() != null ? piggy.getTotalClaimed() : BigDecimal.ZERO;
        boolean canClaim = savedAmount.compareTo(BigDecimal.ZERO) > 0 && savedAmount.compareTo(minClaim) >= 0;

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("savedAmount", savedAmount);
        res.put("totalClaimed", totalClaimed);
        res.put("rate", rate);
        res.put("minClaimAmount", minClaim);
        res.put("canClaim", canClaim);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimPiggyBank() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "当前账号已被限制参与活动");

        BigDecimal minClaim = getPositiveConfig("piggy_bank_min_claim", DEFAULT_PIGGY_MIN_CLAIM);
        ActPiggyBank piggy = piggyBankMapper.selectByUserIdForUpdate(userId);
        if (piggy == null || piggy.getSavedAmount() == null || piggy.getSavedAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "存钱罐暂无可提取金额");
        }
        BigDecimal claimAmount = piggy.getSavedAmount().setScale(4, RoundingMode.DOWN);
        if (claimAmount.compareTo(minClaim) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未达到存钱罐最低提取门槛: " + minClaim);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int updated = piggyBankMapper.claimAllSaved(userId, claimAmount, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "存钱罐提取失败，请重试");
        }

        String orderNo = ActivityNoGenerator.nextNo("PGB");
        walletMutationApi.creditBonus(userId, ACT_PIGGY_BANK, orderNo,
                claimAmount, BigDecimal.ONE, "存钱罐提取");

        BigDecimal newTotalClaimed = (piggy.getTotalClaimed() != null ? piggy.getTotalClaimed() : BigDecimal.ZERO)
                .add(claimAmount);
        return Map.of(
                "orderNo", orderNo,
                "claimedAmount", claimAmount,
                "totalClaimed", newTotalClaimed
        );
    }

    // ===================== 4. 日常复充返利 =====================

    public Map<String, Object> getRedepositBonusInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        BigDecimal todayRecharge = getPeriodApprovedRecharge(userId, "DAILY", today);
        BigDecimal weeklyRecharge = getPeriodApprovedRecharge(userId, "WEEKLY", today);

        List<ActRedepositTier> tiers = redepositTierMapper.selectList(
                new LambdaQueryWrapper<ActRedepositTier>()
                        .eq(ActRedepositTier::getStatus, 1)
                        .orderByAsc(ActRedepositTier::getPeriodType)
                        .orderByAsc(ActRedepositTier::getMinRechargeAmount)
                        .orderByAsc(ActRedepositTier::getId)
        );
        Set<String> claimedKeys = loadClaimedPeriodKeys(userId, ACT_REDEPOSIT_BONUS);

        List<Map<String, Object>> tierVos = new ArrayList<>();
        for (ActRedepositTier tier : tiers) {
            String periodType = normalizePeriodType(tier.getPeriodType());
            BigDecimal currentRecharge = "WEEKLY".equals(periodType) ? weeklyRecharge : todayRecharge;
            String periodKey = buildRedepositPeriodKey(periodType, today, tier.getId());
            boolean claimed = claimedKeys.contains(periodKey);
            boolean eligible = !claimed && currentRecharge.compareTo(tier.getMinRechargeAmount()) >= 0;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", tier.getId());
            item.put("periodType", periodType);
            item.put("minRechargeAmount", tier.getMinRechargeAmount());
            item.put("rewardAmount", tier.getRewardAmount());
            item.put("currentRecharge", currentRecharge);
            item.put("claimed", claimed);
            item.put("eligible", eligible);
            tierVos.add(item);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("todayRecharge", todayRecharge);
        res.put("weeklyRecharge", weeklyRecharge);
        res.put("tiers", tierVos);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimRedepositBonus(Long tierId) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "当前账号已被限制参与活动");

        ActRedepositTier tier = redepositTierMapper.selectById(tierId);
        if (tier == null || tier.getStatus() == null || tier.getStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "复充返利档位不存在或已停用");
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String periodType = normalizePeriodType(tier.getPeriodType());
        BigDecimal currentRecharge = getPeriodApprovedRecharge(userId, periodType, today);
        if (currentRecharge.compareTo(tier.getMinRechargeAmount()) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "周期累计充值未达到该档位门槛");
        }

        String periodKey = buildRedepositPeriodKey(periodType, today, tierId);
        String orderNo = ActivityNoGenerator.nextNo("RDP");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        insertClaimOrThrow(userId, ACT_REDEPOSIT_BONUS, periodKey, tierId.intValue(),
                tier.getRewardAmount(), "日常复充返利(" + periodType + ")", orderNo, now,
                "本周期已领取该复充档位奖励");

        walletMutationApi.creditBonus(userId, ACT_REDEPOSIT_BONUS, orderNo,
                tier.getRewardAmount(), BigDecimal.ONE, "日常复充返利");

        return Map.of("orderNo", orderNo, "rewardAmount", tier.getRewardAmount());
    }

    private BigDecimal getPeriodApprovedRecharge(Long userId, String periodType, LocalDate today) {
        if ("WEEKLY".equals(periodType)) {
            LocalDate monday = today.with(DayOfWeek.MONDAY);
            LocalDateTime start = monday.atStartOfDay();
            LocalDateTime end = LocalDateTime.of(monday.plusDays(6), LocalTime.MAX);
            return safeAmount(walletQueryApi.sumApprovedRechargeByUsersBetween(List.of(userId), start, end));
        }
        RechargeStatsDTO stats = walletQueryApi.getApprovedRechargeStats(
                userId, today.atStartOfDay(), LocalDateTime.of(today, LocalTime.MAX));
        return stats != null ? safeAmount(stats.getTodayApprovedAmount()) : BigDecimal.ZERO;
    }

    private String normalizePeriodType(String raw) {
        return "WEEKLY".equalsIgnoreCase(raw) ? "WEEKLY" : "DAILY";
    }

    private String buildRedepositPeriodKey(String periodType, LocalDate today, Long tierId) {
        if ("WEEKLY".equals(periodType)) {
            String weekKey = String.format("%d-W%02d",
                    today.get(IsoFields.WEEK_BASED_YEAR),
                    today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            return weekKey + ":TIER_" + tierId;
        }
        return today.toString() + ":TIER_" + tierId;
    }

    // ===================== 5. 后台阶梯配置管理 =====================

    public List<ActInvitationTier> listAdminInvitationTiers() {
        return invitationTierMapper.selectList(
                new LambdaQueryWrapper<ActInvitationTier>()
                        .orderByAsc(ActInvitationTier::getInvitedCount)
                        .orderByAsc(ActInvitationTier::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public ActInvitationTier saveInvitationTier(ActInvitationTierSaveReq req) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int status = (req.getStatus() == null || req.getStatus() == 1) ? 1 : 0;
        if (req.getId() != null) {
            ActInvitationTier existing = invitationTierMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "邀请阶梯档位不存在");
            }
            existing.setInvitedCount(req.getInvitedCount());
            existing.setMinRechargeAmount(req.getMinRechargeAmount().setScale(2, RoundingMode.HALF_UP));
            existing.setRewardAmount(req.getRewardAmount().setScale(2, RoundingMode.HALF_UP));
            existing.setStatus(status);
            existing.setUpdateTime(now);
            invitationTierMapper.updateById(existing);
            return existing;
        }
        ActInvitationTier created = new ActInvitationTier();
        created.setInvitedCount(req.getInvitedCount());
        created.setMinRechargeAmount(req.getMinRechargeAmount().setScale(2, RoundingMode.HALF_UP));
        created.setRewardAmount(req.getRewardAmount().setScale(2, RoundingMode.HALF_UP));
        created.setStatus(status);
        created.setCreateTime(now);
        created.setUpdateTime(now);
        invitationTierMapper.insert(created);
        return created;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteInvitationTier(Long id) {
        if (invitationTierMapper.deleteById(id) == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "邀请阶梯档位不存在");
        }
    }

    public List<ActRedepositTier> listAdminRedepositTiers() {
        return redepositTierMapper.selectList(
                new LambdaQueryWrapper<ActRedepositTier>()
                        .orderByAsc(ActRedepositTier::getPeriodType)
                        .orderByAsc(ActRedepositTier::getMinRechargeAmount)
                        .orderByAsc(ActRedepositTier::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public ActRedepositTier saveRedepositTier(ActRedepositTierSaveReq req) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int status = (req.getStatus() == null || req.getStatus() == 1) ? 1 : 0;
        String periodType = normalizePeriodType(req.getPeriodType());
        if (req.getId() != null) {
            ActRedepositTier existing = redepositTierMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "复充阶梯档位不存在");
            }
            existing.setPeriodType(periodType);
            existing.setMinRechargeAmount(req.getMinRechargeAmount().setScale(2, RoundingMode.HALF_UP));
            existing.setRewardAmount(req.getRewardAmount().setScale(2, RoundingMode.HALF_UP));
            existing.setStatus(status);
            existing.setUpdateTime(now);
            redepositTierMapper.updateById(existing);
            return existing;
        }
        ActRedepositTier created = new ActRedepositTier();
        created.setPeriodType(periodType);
        created.setMinRechargeAmount(req.getMinRechargeAmount().setScale(2, RoundingMode.HALF_UP));
        created.setRewardAmount(req.getRewardAmount().setScale(2, RoundingMode.HALF_UP));
        created.setStatus(status);
        created.setCreateTime(now);
        created.setUpdateTime(now);
        redepositTierMapper.insert(created);
        return created;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRedepositTier(Long id) {
        if (redepositTierMapper.deleteById(id) == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "复充阶梯档位不存在");
        }
    }

    // ===================== 内部工具 =====================

    private Set<String> loadClaimedPeriodKeys(Long userId, String actType) {
        return rewardClaimMapper.selectList(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .select(ActRewardClaim::getPeriodKey)
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, actType)
        ).stream().map(ActRewardClaim::getPeriodKey).collect(Collectors.toSet());
    }

    private void insertClaimOrThrow(Long userId, String actType, String periodKey, int gearNo,
                                    BigDecimal rewardAmount, String rewardDesc, String orderNo,
                                    LocalDateTime now, String duplicateMsg) {
        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(actType);
        claim.setPeriodKey(periodKey);
        claim.setGearNo(gearNo);
        claim.setRewardAmount(rewardAmount);
        claim.setRewardDesc(rewardDesc);
        claim.setOrderNo(orderNo);
        claim.setCreateTime(now);
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, duplicateMsg);
        }
    }

    private BigDecimal getPositiveConfig(String key, BigDecimal fallback) {
        BigDecimal val = sysConfigQueryApi.getDecimal(key, fallback);
        return (val == null || val.compareTo(BigDecimal.ZERO) < 0) ? fallback : val;
    }

    private BigDecimal safeAmount(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }
}
