package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.RechargeApprovedEvent;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.*;
import com.gamenext.member.entity.*;
import com.gamenext.member.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberGrowthService {

    public static final String BIZ_AGENT_REBATE = "AGENT_REBATE";
    public static final String BIZ_VIP_REWARD = "VIP_REWARD";
    public static final String BIZ_WASH_REBATE = "WASH_REBATE";
    private static final BigDecimal MIN_WASH_CLAIM = new BigDecimal("1.0000");

    private static final Map<Integer, BigDecimal> REBATE_RATES = Map.of(
            1, new BigDecimal("0.0060"),
            2, new BigDecimal("0.0030"),
            3, new BigDecimal("0.0020"),
            4, new BigDecimal("0.0015"),
            5, new BigDecimal("0.0010"),
            6, new BigDecimal("0.0005")
    );

    private final MemberUserMapper memberUserMapper;
    private final MemberAgentRelationMapper agentRelationMapper;
    private final MemberRebateWalletMapper rebateWalletMapper;
    private final MemberRebateRecordMapper rebateRecordMapper;
    private final MemberVipConfigMapper vipConfigMapper;
    private final MemberVipRewardRecordMapper vipRewardRecordMapper;
    private final MemberVipLogMapper vipLogMapper;
    private final MemberWashPoolMapper washPoolMapper;
    private final MemberWashRecordMapper washRecordMapper;
    private final MemberRebateConfigMapper rebateConfigMapper;
    private final WalletMutationApi walletMutationApi;
    private final WalletQueryApi walletQueryApi;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final MemberLoginLogMapper memberLoginLogMapper;

    // ===================== 领域事件核心处理（由 Listener 在 REQUIRES_NEW 事务中调用） =====================

    public void handleBetSettled(BetSettledEvent event) {
        if (event.validBetAmount() == null || event.validBetAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal validBet = event.validBetAmount().setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // 1. 代理 1~6 级返佣累加
        List<MemberAgentRelation> relations = agentRelationMapper.selectList(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getUserId, event.userId())
                        .orderByAsc(MemberAgentRelation::getDistance)
        );
        Map<Integer, MemberRebateConfig> rebateConfigMap = loadRebateConfigMap();
        boolean antiSelfBrush = isAntiSelfBrushEnabled();
        MemberLoginLog subLatestLog = (antiSelfBrush && !relations.isEmpty())
                ? findLatestLoginLog(event.userId())
                : null;
        for (MemberAgentRelation rel : relations) {
            if (antiSelfBrush && isSameIpOrDevice(subLatestLog, findLatestLoginLog(rel.getAncestorId()))) {
                log.warn("代理反自刷门禁触发，跳过返佣: orderNo={}, fromUserId={}, beneficiaryId={}, distance={}",
                        event.orderNo(), event.userId(), rel.getAncestorId(), rel.getDistance());
                continue;
            }
            BigDecimal rate = resolveRebateRate(rel.getDistance(), rebateConfigMap);
            if (rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal rebateAmount = validBet.multiply(rate).setScale(4, RoundingMode.HALF_UP);
            if (rebateAmount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            ensureRebateWallet(rel.getAncestorId(), now);
            rebateWalletMapper.addPendingAmount(rel.getAncestorId(), rebateAmount, now);

            MemberRebateRecord record = new MemberRebateRecord();
            record.setOrderNo(event.orderNo());
            record.setBeneficiaryId(rel.getAncestorId());
            record.setFromUserId(event.userId());
            record.setDistance(rel.getDistance());
            record.setGameKind(event.gameKind());
            record.setBetAmount(validBet);
            record.setRebateRate(rate);
            record.setRebateAmount(rebateAmount);
            record.setCreateTime(now);
            rebateRecordMapper.insert(record);
        }

        // 2. 下注会员 VIP 经验累加（1元 = 1经验）并只升不降升级
        long expDelta = validBet.setScale(0, RoundingMode.DOWN).longValue();
        if (expDelta > 0) {
            addVipExpAndUpgrade(event.userId(), "BET", event.orderNo(), expDelta, now);
        }

        // 3. 累加会员洗码池待洗码投注额
        ensureWashPool(event.userId(), now);
        washPoolMapper.addPendingBet(event.userId(), validBet, now);
    }

    public void handleRechargeApproved(RechargeApprovedEvent event) {
        if (event.amount() == null || event.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long expDelta = event.amount().multiply(BigDecimal.TEN).setScale(0, RoundingMode.DOWN).longValue();
        if (expDelta > 0) {
            addVipExpAndUpgrade(event.userId(), "RECHARGE", event.orderNo(), expDelta, now);
        }
    }

    private void addVipExpAndUpgrade(Long userId, String sourceType, String sourceOrderNo, long expDelta, LocalDateTime now) {
        MemberUser user = memberUserMapper.selectByIdForUpdate(userId);
        if (user == null) {
            return;
        }
        int oldLevel = user.getVipLevel() == null ? 0 : user.getVipLevel();
        long oldExp = user.getVipExp() == null ? 0L : user.getVipExp();
        long newExp = oldExp + expDelta;

        List<MemberVipConfig> configs = listVipConfigs();
        int matchedLevel = oldLevel;
        for (MemberVipConfig cfg : configs) {
            if (newExp >= cfg.getRequiredExp() && cfg.getLevelId() > matchedLevel) {
                matchedLevel = cfg.getLevelId();
            }
        }

        user.setVipExp(newExp);
        user.setVipLevel(matchedLevel);
        user.setUpdateTime(now);
        memberUserMapper.updateById(user);

        MemberVipLog log = new MemberVipLog();
        log.setUserId(userId);
        log.setSourceType(sourceType);
        log.setSourceOrderNo(sourceOrderNo);
        log.setExpDelta(expDelta);
        log.setExpAfter(newExp);
        log.setLevelBefore(oldLevel);
        log.setLevelAfter(matchedLevel);
        log.setCreateTime(now);
        vipLogMapper.insert(log);
    }

    // ===================== H5 推广返佣 =====================

    public PromotionOverviewVO getPromotionOverview() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberRebateWallet wallet = ensureRebateWallet(userId, now);

        Long directCount = agentRelationMapper.selectCount(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getAncestorId, userId)
                        .eq(MemberAgentRelation::getDistance, 1)
        );
        Long teamCount = agentRelationMapper.selectCount(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getAncestorId, userId)
        );

        PromotionOverviewVO vo = new PromotionOverviewVO();
        vo.setInviteCode(user.getInviteCode());
        vo.setDirectCount(directCount == null ? 0L : directCount);
        vo.setTeamCount(teamCount == null ? 0L : teamCount);
        vo.setPendingRebate(wallet.getPendingAmount());
        vo.setTotalClaimedRebate(wallet.getTotalClaimedAmount());
        return vo;
    }

    public PageResult<TeamMemberVO> pageTeamMembers(TeamPageQuery query) {
        Long userId = SecurityUtils.getCurrentUserId();
        if (Boolean.TRUE.equals(query.getOnlyUnrecharged())) {
            List<MemberAgentRelation> all = agentRelationMapper.selectList(
                    new LambdaQueryWrapper<MemberAgentRelation>()
                            .eq(MemberAgentRelation::getAncestorId, userId)
                            .eq(query.getDistance() != null, MemberAgentRelation::getDistance, query.getDistance())
                            .orderByAsc(MemberAgentRelation::getDistance)
                            .orderByDesc(MemberAgentRelation::getCreateTime)
            );
            if (all.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
            }
            List<Long> allIds = all.stream().map(MemberAgentRelation::getUserId).toList();
            Map<Long, BigDecimal> depositMap = walletQueryApi.batchSumApprovedRecharge(allIds);
            List<MemberAgentRelation> filtered = all.stream()
                    .filter(rel -> depositMap.getOrDefault(rel.getUserId(), BigDecimal.ZERO).compareTo(BigDecimal.ZERO) <= 0)
                    .toList();
            long total = filtered.size();
            int fromIndex = (int) Math.min((query.getPageNo() - 1) * query.getPageSize(), total);
            int toIndex = (int) Math.min(fromIndex + query.getPageSize(), total);
            List<MemberAgentRelation> pageRecords = filtered.subList(fromIndex, toIndex);
            if (pageRecords.isEmpty()) {
                return PageResult.of(Collections.emptyList(), total, query.getPageNo(), query.getPageSize());
            }
            List<Long> subIds = pageRecords.stream().map(MemberAgentRelation::getUserId).toList();
            Map<Long, MemberUser> userMap = memberUserMapper.selectBatchIds(subIds).stream()
                    .collect(Collectors.toMap(MemberUser::getId, u -> u));
            List<TeamMemberVO> vos = pageRecords.stream().map(rel -> {
                MemberUser sub = userMap.get(rel.getUserId());
                TeamMemberVO vo = new TeamMemberVO();
                vo.setUserId(rel.getUserId());
                vo.setAccount(sub != null ? sub.getAccount() : "");
                vo.setNickname(sub != null ? sub.getNickname() : "");
                vo.setDistance(rel.getDistance());
                vo.setVipLevel(sub != null && sub.getVipLevel() != null ? sub.getVipLevel() : 0);
                vo.setCreateTime(rel.getCreateTime());
                return vo;
            }).toList();
            return PageResult.of(vos, total, query.getPageNo(), query.getPageSize());
        }

        Page<MemberAgentRelation> page = agentRelationMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getAncestorId, userId)
                        .eq(query.getDistance() != null, MemberAgentRelation::getDistance, query.getDistance())
                        .orderByAsc(MemberAgentRelation::getDistance)
                        .orderByDesc(MemberAgentRelation::getCreateTime)
        );
        List<MemberAgentRelation> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> subIds = records.stream().map(MemberAgentRelation::getUserId).toList();
        Map<Long, MemberUser> userMap = memberUserMapper.selectBatchIds(subIds).stream()
                .collect(Collectors.toMap(MemberUser::getId, u -> u));

        List<TeamMemberVO> vos = records.stream().map(rel -> {
            MemberUser sub = userMap.get(rel.getUserId());
            TeamMemberVO vo = new TeamMemberVO();
            vo.setUserId(rel.getUserId());
            vo.setAccount(sub != null ? sub.getAccount() : "");
            vo.setNickname(sub != null ? sub.getNickname() : "");
            vo.setDistance(rel.getDistance());
            vo.setVipLevel(sub != null && sub.getVipLevel() != null ? sub.getVipLevel() : 0);
            vo.setCreateTime(rel.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public SubordinatePageVO getSubordinates(Integer level, long page, long size) {
        return getSubordinates(level, page, size, false);
    }

    public SubordinatePageVO getSubordinates(Integer level, long page, long size, Boolean onlyUnrecharged) {
        return getSubordinates(level, page, size, onlyUnrecharged, null);
    }

    public SubordinatePageVO getSubordinates(Integer level, long page, long size, Boolean onlyUnrecharged, String filter) {
        Long userId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(page, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        List<Long> allSubIds = agentRelationMapper.selectList(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .select(MemberAgentRelation::getUserId)
                        .eq(MemberAgentRelation::getAncestorId, userId)
        ).stream().map(MemberAgentRelation::getUserId).distinct().toList();

        if (allSubIds.isEmpty()) {
            return new SubordinatePageVO(Collections.emptyList(), 0L, safePage, safeSize, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime todayEndInclusive = today.plusDays(1).atStartOfDay().minusNanos(1);
        LocalDateTime todayEndExclusive = today.plusDays(1).atStartOfDay();

        BigDecimal todayTeamDeposit = walletQueryApi.sumApprovedRechargeByUsersBetween(allSubIds, todayStart, todayEndInclusive);
        BigDecimal todayTeamBet = gameStatsQueryApi.sumValidBetByUsersBetween(allSubIds, todayStart, todayEndExclusive);

        String normFilter = StringUtils.hasText(filter) ? filter.trim().toUpperCase(Locale.ROOT) : "ALL";
        if ("ALL".equals(normFilter) && Boolean.TRUE.equals(onlyUnrecharged)) {
            normFilter = "PENDING_FIRST_RECHARGE";
        }
        Integer effectiveLevel = "DIRECT".equals(normFilter) ? Integer.valueOf(1) : level;

        boolean needFullFilter = "PENDING_FIRST_RECHARGE".equals(normFilter)
                || "FIRST_RECHARGED".equals(normFilter)
                || "INACTIVE_7D".equals(normFilter);

        List<MemberAgentRelation> records;
        long total;
        Map<Long, BigDecimal> depositMap;
        Map<Long, LocalDateTime> lastLoginMap = null;

        if (needFullFilter) {
            List<MemberAgentRelation> candidates = agentRelationMapper.selectList(
                    new LambdaQueryWrapper<MemberAgentRelation>()
                            .eq(MemberAgentRelation::getAncestorId, userId)
                            .eq(effectiveLevel != null, MemberAgentRelation::getDistance, effectiveLevel)
                            .orderByAsc(MemberAgentRelation::getDistance)
                            .orderByDesc(MemberAgentRelation::getCreateTime)
            );
            if (candidates.isEmpty()) {
                return new SubordinatePageVO(Collections.emptyList(), 0L, safePage, safeSize, todayTeamDeposit, todayTeamBet);
            }
            List<Long> candidateIds = candidates.stream().map(MemberAgentRelation::getUserId).toList();
            depositMap = walletQueryApi.batchSumApprovedRecharge(candidateIds);
            LocalDateTime inactiveCutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(7);
            if ("INACTIVE_7D".equals(normFilter)) {
                lastLoginMap = loadLastLoginMap(candidateIds);
            }
            Map<Long, MemberUser> candidateUserMap = "INACTIVE_7D".equals(normFilter)
                    ? memberUserMapper.selectBatchIds(candidateIds).stream()
                            .collect(Collectors.toMap(MemberUser::getId, u -> u))
                    : Collections.emptyMap();
            Map<Long, LocalDateTime> finalLoginMapForFilter = lastLoginMap;

            String finalNormFilter = normFilter;
            List<MemberAgentRelation> filtered = candidates.stream()
                    .filter(rel -> {
                        BigDecimal dep = depositMap.getOrDefault(rel.getUserId(), BigDecimal.ZERO);
                        if ("PENDING_FIRST_RECHARGE".equals(finalNormFilter)) {
                            return dep.compareTo(BigDecimal.ZERO) <= 0;
                        }
                        if ("FIRST_RECHARGED".equals(finalNormFilter)) {
                            return dep.compareTo(BigDecimal.ZERO) > 0;
                        }
                        if ("INACTIVE_7D".equals(finalNormFilter)) {
                            LocalDateTime lastActive = finalLoginMapForFilter != null
                                    ? finalLoginMapForFilter.get(rel.getUserId()) : null;
                            if (lastActive == null) {
                                MemberUser u = candidateUserMap.get(rel.getUserId());
                                lastActive = u != null && u.getCreateTime() != null ? u.getCreateTime() : rel.getCreateTime();
                            }
                            return lastActive != null && lastActive.isBefore(inactiveCutoff);
                        }
                        return true;
                    })
                    .toList();
            total = filtered.size();
            int fromIndex = (int) Math.min((safePage - 1) * safeSize, total);
            int toIndex = (int) Math.min(fromIndex + safeSize, total);
            records = filtered.subList(fromIndex, toIndex);
        } else {
            Page<MemberAgentRelation> pageResult = agentRelationMapper.selectPage(
                    new Page<>(safePage, safeSize),
                    new LambdaQueryWrapper<MemberAgentRelation>()
                            .eq(MemberAgentRelation::getAncestorId, userId)
                            .eq(effectiveLevel != null, MemberAgentRelation::getDistance, effectiveLevel)
                            .orderByAsc(MemberAgentRelation::getDistance)
                            .orderByDesc(MemberAgentRelation::getCreateTime)
            );
            records = pageResult.getRecords();
            total = pageResult.getTotal();
            depositMap = null;
        }

        if (records.isEmpty()) {
            return new SubordinatePageVO(
                    Collections.emptyList(),
                    total,
                    safePage,
                    safeSize,
                    todayTeamDeposit,
                    todayTeamBet
            );
        }

        List<Long> pageSubIds = records.stream().map(MemberAgentRelation::getUserId).toList();
        Map<Long, MemberUser> userMap = memberUserMapper.selectBatchIds(pageSubIds).stream()
                .collect(Collectors.toMap(MemberUser::getId, u -> u));
        Map<Long, BigDecimal> finalDepositMap = depositMap != null
                ? depositMap
                : walletQueryApi.batchSumApprovedRecharge(pageSubIds);
        Map<Long, BigDecimal> betMap = gameStatsQueryApi.batchGetTotalValidBet(pageSubIds);
        Map<Long, LocalDateTime> finalLastLoginMap = lastLoginMap != null
                ? lastLoginMap
                : loadLastLoginMap(pageSubIds);

        List<SubordinateItemVO> items = records.stream().map(rel -> {
            MemberUser sub = userMap.get(rel.getUserId());
            BigDecimal dep = finalDepositMap.getOrDefault(rel.getUserId(), BigDecimal.ZERO);
            SubordinateItemVO vo = new SubordinateItemVO();
            vo.setMemberId(rel.getUserId());
            vo.setUsernameMasked(maskUsername(sub != null ? sub.getAccount() : ""));
            vo.setVipLevel(sub != null && sub.getVipLevel() != null ? sub.getVipLevel() : 0);
            vo.setLevel(rel.getDistance());
            vo.setTotalDeposit(dep);
            vo.setTotalBet(betMap.getOrDefault(rel.getUserId(), BigDecimal.ZERO));
            vo.setCreatedAt(sub != null && sub.getCreateTime() != null ? sub.getCreateTime() : rel.getCreateTime());
            vo.setLastLoginTime(finalLastLoginMap.get(rel.getUserId()));
            vo.setFirstRecharged(dep.compareTo(BigDecimal.ZERO) > 0);
            return vo;
        }).toList();

        return new SubordinatePageVO(
                items,
                total,
                safePage,
                safeSize,
                todayTeamDeposit,
                todayTeamBet
        );
    }

    private Map<Long, LocalDateTime> loadLastLoginMap(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, LocalDateTime> map = new HashMap<>();
        List<MemberLoginLogMapper.UserLastLoginRow> rows = memberLoginLogMapper.batchLastLoginTime(userIds);
        if (rows != null) {
            for (MemberLoginLogMapper.UserLastLoginRow row : rows) {
                if (row.getUserId() != null && row.getLastLoginTime() != null) {
                    map.put(row.getUserId(), row.getLastLoginTime());
                }
            }
        }
        return map;
    }

    private String maskUsername(String account) {
        if (!StringUtils.hasText(account)) {
            return "***";
        }
        String trimmed = account.trim();
        int len = trimmed.length();
        if (len <= 1) {
            return "*";
        }
        if (len <= 3) {
            return trimmed.charAt(0) + "****" + trimmed.charAt(len - 1);
        }
        return trimmed.substring(0, 2) + "****" + trimmed.substring(len - 2);
    }

    @Transactional(rollbackFor = Exception.class)
    public ClaimResultVO claimRebate() {
        Long userId = SecurityUtils.getCurrentUserId();
        requireMember(userId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberRebateWallet wallet = ensureRebateWallet(userId, now);

        BigDecimal pending = wallet.getPendingAmount();
        if (pending == null || pending.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "暂无可领取返佣");
        }

        int updated = rebateWalletMapper.claimAllPending(userId, pending, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "返佣已被领取，请勿重复操作");
        }

        String orderNo = nextOrderNo("REB");
        walletMutationApi.creditBonus(userId, BIZ_AGENT_REBATE, orderNo, pending, BigDecimal.ONE, "代理返佣一键领取");
        return new ClaimResultVO(orderNo, pending);
    }

    // ===================== H5 VIP 成长与礼金 =====================

    public VipOverviewVO getVipOverview() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        int currentLevel = user.getVipLevel() == null ? 0 : user.getVipLevel();
        long currentExp = user.getVipExp() == null ? 0L : user.getVipExp();

        List<MemberVipConfig> configs = listVipConfigs();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String weekKey = currentWeekKey(today);
        String monthKey = currentMonthKey(today);

        List<MemberVipRewardRecord> records = vipRewardRecordMapper.selectList(
                new LambdaQueryWrapper<MemberVipRewardRecord>()
                        .eq(MemberVipRewardRecord::getUserId, userId)
        );
        Set<String> claimedSet = records.stream()
                .map(r -> r.getRewardType() + ":" + r.getLevelId() + ":" + r.getPeriodKey())
                .collect(Collectors.toSet());

        long nextLevelExp = configs.stream()
                .filter(c -> c.getLevelId() == currentLevel + 1)
                .map(MemberVipConfig::getRequiredExp)
                .findFirst()
                .orElse(currentExp);

        BigDecimal currentWashRate = configs.stream()
                .filter(c -> c.getLevelId() == currentLevel)
                .map(MemberVipConfig::getWashRate)
                .findFirst()
                .orElse(new BigDecimal("0.001000"));

        List<VipOverviewVO.VipLevelItemVO> levelItems = configs.stream().map(cfg -> {
            VipOverviewVO.VipLevelItemVO item = new VipOverviewVO.VipLevelItemVO();
            item.setLevelId(cfg.getLevelId());
            item.setLevelName(cfg.getLevelName());
            item.setRequiredExp(cfg.getRequiredExp());
            item.setUpgradeBonus(cfg.getUpgradeBonus());
            item.setWeeklyBonus(cfg.getWeeklyBonus());
            item.setMonthlyBonus(cfg.getMonthlyBonus());
            item.setWashRate(cfg.getWashRate());
            item.setUnlocked(currentLevel >= cfg.getLevelId());
            item.setUpgradeClaimed(claimedSet.contains("UPGRADE:" + cfg.getLevelId() + ":ALL"));
            item.setWeeklyClaimed(claimedSet.contains("WEEKLY:" + cfg.getLevelId() + ":" + weekKey));
            item.setMonthlyClaimed(claimedSet.contains("MONTHLY:" + cfg.getLevelId() + ":" + monthKey));
            return item;
        }).toList();

        VipOverviewVO vo = new VipOverviewVO();
        vo.setVipLevel(currentLevel);
        vo.setVipExp(currentExp);
        vo.setNextLevelExp(nextLevelExp);
        vo.setWashRate(currentWashRate);
        vo.setLevels(levelItems);
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public ClaimResultVO claimVipReward(VipClaimRewardReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        int currentLevel = user.getVipLevel() == null ? 0 : user.getVipLevel();
        Integer levelId = req.getLevelId();
        String rewardType = req.getRewardType().trim().toUpperCase();

        if (levelId < 0 || levelId > 10) {
            throw new BizException(ErrorCode.PARAM_ERROR, "无效的 VIP 等级");
        }
        if (currentLevel < levelId) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前 VIP 等级不足，暂不可领取");
        }

        MemberVipConfig cfg = vipConfigMapper.selectById(levelId);
        if (cfg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "VIP 等级配置不存在");
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String periodKey;
        BigDecimal bonusAmount;
        switch (rewardType) {
            case "UPGRADE" -> {
                periodKey = "ALL";
                bonusAmount = cfg.getUpgradeBonus();
            }
            case "WEEKLY" -> {
                periodKey = currentWeekKey(today);
                bonusAmount = cfg.getWeeklyBonus();
            }
            case "MONTHLY" -> {
                periodKey = currentMonthKey(today);
                bonusAmount = cfg.getMonthlyBonus();
            }
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "礼金类型仅支持 UPGRADE/WEEKLY/MONTHLY");
        }

        if (bonusAmount == null || bonusAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该等级暂无此项礼金可领取");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String orderNo = nextOrderNo("VIP");

        MemberVipRewardRecord record = new MemberVipRewardRecord();
        record.setOrderNo(orderNo);
        record.setUserId(userId);
        record.setRewardType(rewardType);
        record.setLevelId(levelId);
        record.setPeriodKey(periodKey);
        record.setAmount(bonusAmount);
        record.setCreateTime(now);
        try {
            vipRewardRecordMapper.insert(record);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "该项 VIP 礼金已领取，请勿重复操作");
        }

        walletMutationApi.creditBonus(
                userId, BIZ_VIP_REWARD, orderNo, bonusAmount, BigDecimal.ONE,
                "VIP" + levelId + "礼金领取(" + rewardType + ")"
        );
        return new ClaimResultVO(orderNo, bonusAmount);
    }

    // ===================== H5 洗码池 =====================

    public WashInfoVO getWashInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        int vipLevel = user.getVipLevel() == null ? 0 : user.getVipLevel();
        MemberVipConfig cfg = vipConfigMapper.selectById(vipLevel);
        BigDecimal washRate = cfg != null ? cfg.getWashRate() : new BigDecimal("0.001000");

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberWashPool pool = ensureWashPool(userId, now);
        BigDecimal pendingBet = pool.getPendingBetAmount();
        BigDecimal estimatedWash = pendingBet.multiply(washRate).setScale(4, RoundingMode.HALF_UP);

        WashInfoVO vo = new WashInfoVO();
        vo.setVipLevel(vipLevel);
        vo.setWashRate(washRate);
        vo.setPendingBetAmount(pendingBet);
        vo.setEstimatedWashAmount(estimatedWash);
        vo.setMinClaimAmount(MIN_WASH_CLAIM);
        vo.setTotalWashedAmount(pool.getTotalWashedAmount());
        vo.setCanClaim(estimatedWash.compareTo(MIN_WASH_CLAIM) >= 0);
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public ClaimResultVO claimWash() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        int vipLevel = user.getVipLevel() == null ? 0 : user.getVipLevel();
        MemberVipConfig cfg = vipConfigMapper.selectById(vipLevel);
        BigDecimal washRate = cfg != null ? cfg.getWashRate() : new BigDecimal("0.001000");

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberWashPool pool = ensureWashPool(userId, now);
        BigDecimal pendingBet = pool.getPendingBetAmount();
        if (pendingBet == null || pendingBet.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未达到最低洗码领取门槛 1.00");
        }

        BigDecimal washAmount = pendingBet.multiply(washRate).setScale(4, RoundingMode.HALF_UP);
        if (washAmount.compareTo(MIN_WASH_CLAIM) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未达到最低洗码领取门槛 1.00");
        }

        int updated = washPoolMapper.claimWash(userId, pendingBet, pendingBet, washAmount, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "洗码已清算，请勿重复操作");
        }

        String orderNo = nextOrderNo("WSH");
        MemberWashRecord record = new MemberWashRecord();
        record.setOrderNo(orderNo);
        record.setUserId(userId);
        record.setBetAmount(pendingBet);
        record.setWashRate(washRate);
        record.setWashAmount(washAmount);
        record.setVipLevel(vipLevel);
        record.setCreateTime(now);
        washRecordMapper.insert(record);

        walletMutationApi.creditBonus(userId, BIZ_WASH_REBATE, orderNo, washAmount, BigDecimal.ONE, "会员手动洗码领取");
        return new ClaimResultVO(orderNo, washAmount);
    }

    // ===================== Admin 查询 =====================

    public PageResult<RebateRecordVO> pageAdminRebateRecords(AdminRebateRecordQuery query) {
        List<Long> beneficiaryIds = findUserIdsByAccountIfPresent(query.getBeneficiaryAccount());
        if (beneficiaryIds != null && beneficiaryIds.isEmpty()) {
            return PageResult.of(Collections.emptyList(), 0, query.getPageNo(), query.getPageSize());
        }
        List<Long> fromIds = findUserIdsByAccountIfPresent(query.getFromAccount());
        if (fromIds != null && fromIds.isEmpty()) {
            return PageResult.of(Collections.emptyList(), 0, query.getPageNo(), query.getPageSize());
        }

        Page<MemberRebateRecord> page = rebateRecordMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MemberRebateRecord>()
                        .in(beneficiaryIds != null, MemberRebateRecord::getBeneficiaryId, beneficiaryIds)
                        .in(fromIds != null, MemberRebateRecord::getFromUserId, fromIds)
                        .eq(StringUtils.hasText(query.getOrderNo()), MemberRebateRecord::getOrderNo,
                                query.getOrderNo() == null ? null : query.getOrderNo().trim())
                        .eq(query.getDistance() != null, MemberRebateRecord::getDistance, query.getDistance())
                        .orderByDesc(MemberRebateRecord::getId)
        );
        List<MemberRebateRecord> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Set<Long> userIds = new HashSet<>();
        records.forEach(r -> {
            userIds.add(r.getBeneficiaryId());
            userIds.add(r.getFromUserId());
        });
        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(userIds);

        List<RebateRecordVO> vos = records.stream().map(r -> {
            RebateRecordVO vo = new RebateRecordVO();
            vo.setId(r.getId());
            vo.setOrderNo(r.getOrderNo());
            vo.setBeneficiaryId(r.getBeneficiaryId());
            MemberBriefDTO b = memberMap.get(r.getBeneficiaryId());
            vo.setBeneficiaryAccount(b != null ? b.getAccount() : "");
            vo.setFromUserId(r.getFromUserId());
            MemberBriefDTO f = memberMap.get(r.getFromUserId());
            vo.setFromAccount(f != null ? f.getAccount() : "");
            vo.setDistance(r.getDistance());
            vo.setGameKind(r.getGameKind());
            vo.setBetAmount(r.getBetAmount());
            vo.setRebateRate(r.getRebateRate());
            vo.setRebateAmount(r.getRebateAmount());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<MemberRebateConfigVO> listAdminRebateConfigs() {
        return rebateConfigMapper.selectList(
                new LambdaQueryWrapper<MemberRebateConfig>().orderByAsc(MemberRebateConfig::getLevelNo)
        ).stream().map(this::toRebateConfigVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRebateConfig(Long id, RebateConfigUpdateReq req) {
        MemberRebateConfig existing = rebateConfigMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "返佣比例配置不存在");
        }
        if (req.getRebateRate().compareTo(BigDecimal.ZERO) < 0
                || req.getRebateRate().compareTo(new BigDecimal("0.1")) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "返佣比例必须在 0 到 0.1 之间");
        }
        if (req.getStatus() != 0 && req.getStatus() != 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态仅支持 0 或 1");
        }
        existing.setLevelName(req.getLevelName().trim());
        existing.setRebateRate(req.getRebateRate().setScale(4, RoundingMode.HALF_UP));
        existing.setStatus(req.getStatus());
        existing.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        rebateConfigMapper.updateById(existing);
    }

    private Map<Integer, MemberRebateConfig> loadRebateConfigMap() {
        List<MemberRebateConfig> list = rebateConfigMapper.selectList(
                new LambdaQueryWrapper<MemberRebateConfig>().orderByAsc(MemberRebateConfig::getLevelNo)
        );
        return list.stream().collect(Collectors.toMap(MemberRebateConfig::getLevelNo, c -> c, (a, b) -> a));
    }

    private BigDecimal resolveRebateRate(Integer distance, Map<Integer, MemberRebateConfig> configMap) {
        MemberRebateConfig cfg = configMap.get(distance);
        if (cfg != null) {
            if (cfg.getStatus() == null || cfg.getStatus() != 1) {
                return null;
            }
            return cfg.getRebateRate();
        }
        return REBATE_RATES.get(distance);
    }

    private MemberRebateConfigVO toRebateConfigVO(MemberRebateConfig c) {
        MemberRebateConfigVO vo = new MemberRebateConfigVO();
        vo.setId(c.getId());
        vo.setLevelNo(c.getLevelNo());
        vo.setLevelName(c.getLevelName());
        vo.setRebateRate(c.getRebateRate());
        vo.setStatus(c.getStatus());
        vo.setUpdateTime(c.getUpdateTime());
        return vo;
    }

    public List<MemberVipConfig> listVipConfigs() {
        return vipConfigMapper.selectList(
                new LambdaQueryWrapper<MemberVipConfig>().orderByAsc(MemberVipConfig::getLevelId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateVipConfig(Integer levelId, VipConfigUpdateReq req) {
        MemberVipConfig config = vipConfigMapper.selectById(levelId);
        if (config == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "VIP 等级配置不存在: " + levelId);
        }
        if (StringUtils.hasText(req.getLevelName())) {
            config.setLevelName(req.getLevelName().trim());
        }
        if (req.getRequiredExp() != null) {
            config.setRequiredExp(req.getRequiredExp());
        }
        if (req.getUpgradeBonus() != null) {
            config.setUpgradeBonus(req.getUpgradeBonus().setScale(4, RoundingMode.HALF_UP));
        }
        if (req.getWeeklyBonus() != null) {
            config.setWeeklyBonus(req.getWeeklyBonus().setScale(4, RoundingMode.HALF_UP));
        }
        if (req.getMonthlyBonus() != null) {
            config.setMonthlyBonus(req.getMonthlyBonus().setScale(4, RoundingMode.HALF_UP));
        }
        if (req.getWashRate() != null) {
            config.setWashRate(req.getWashRate().setScale(4, RoundingMode.HALF_UP));
        }
        vipConfigMapper.updateById(config);
    }

    public PageResult<VipLogVO> pageAdminVipLogs(AdminVipLogQuery query) {
        List<Long> userIds = findUserIdsByAccountIfPresent(query.getMemberAccount());
        if (userIds != null && userIds.isEmpty()) {
            return PageResult.of(Collections.emptyList(), 0, query.getPageNo(), query.getPageSize());
        }

        Page<MemberVipLog> page = vipLogMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MemberVipLog>()
                        .in(userIds != null, MemberVipLog::getUserId, userIds)
                        .eq(StringUtils.hasText(query.getSourceType()), MemberVipLog::getSourceType,
                                query.getSourceType() == null ? null : query.getSourceType().trim().toUpperCase())
                        .orderByDesc(MemberVipLog::getId)
        );
        List<MemberVipLog> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(
                records.stream().map(MemberVipLog::getUserId).toList()
        );
        List<VipLogVO> vos = records.stream().map(l -> {
            VipLogVO vo = new VipLogVO();
            vo.setId(l.getId());
            vo.setUserId(l.getUserId());
            MemberBriefDTO m = memberMap.get(l.getUserId());
            vo.setMemberAccount(m != null ? m.getAccount() : "");
            vo.setSourceType(l.getSourceType());
            vo.setSourceOrderNo(l.getSourceOrderNo());
            vo.setExpDelta(l.getExpDelta());
            vo.setExpAfter(l.getExpAfter());
            vo.setLevelBefore(l.getLevelBefore());
            vo.setLevelAfter(l.getLevelAfter());
            vo.setCreateTime(l.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<WashRecordVO> pageAdminWashRecords(AdminWashRecordQuery query) {
        List<Long> userIds = findUserIdsByAccountIfPresent(query.getMemberAccount());
        if (userIds != null && userIds.isEmpty()) {
            return PageResult.of(Collections.emptyList(), 0, query.getPageNo(), query.getPageSize());
        }

        Page<MemberWashRecord> page = washRecordMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MemberWashRecord>()
                        .in(userIds != null, MemberWashRecord::getUserId, userIds)
                        .eq(StringUtils.hasText(query.getOrderNo()), MemberWashRecord::getOrderNo,
                                query.getOrderNo() == null ? null : query.getOrderNo().trim())
                        .orderByDesc(MemberWashRecord::getId)
        );
        List<MemberWashRecord> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(
                records.stream().map(MemberWashRecord::getUserId).toList()
        );
        List<WashRecordVO> vos = records.stream().map(r -> {
            WashRecordVO vo = new WashRecordVO();
            vo.setId(r.getId());
            vo.setOrderNo(r.getOrderNo());
            vo.setUserId(r.getUserId());
            MemberBriefDTO m = memberMap.get(r.getUserId());
            vo.setMemberAccount(m != null ? m.getAccount() : "");
            vo.setBetAmount(r.getBetAmount());
            vo.setWashRate(r.getWashRate());
            vo.setWashAmount(r.getWashAmount());
            vo.setVipLevel(r.getVipLevel());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    // ===================== H5 独立记录子列表 =====================

    public PageResult<MemberVipRewardRecord> pageH5VipRewardRecords(long page, long size) {
        Long userId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(1L, page);
        long safeSize = Math.min(Math.max(1L, size), 100L);
        Page<MemberVipRewardRecord> p = vipRewardRecordMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<MemberVipRewardRecord>()
                        .eq(MemberVipRewardRecord::getUserId, userId)
                        .orderByDesc(MemberVipRewardRecord::getId)
        );
        return PageResult.of(p);
    }

    public PageResult<WashRecordVO> pageH5WashRecords(long page, long size) {
        Long userId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(1L, page);
        long safeSize = Math.min(Math.max(1L, size), 100L);
        Page<MemberWashRecord> p = washRecordMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<MemberWashRecord>()
                        .eq(MemberWashRecord::getUserId, userId)
                        .orderByDesc(MemberWashRecord::getId)
        );
        List<WashRecordVO> vos = p.getRecords().stream().map(r -> {
            WashRecordVO vo = new WashRecordVO();
            vo.setId(r.getId());
            vo.setOrderNo(r.getOrderNo());
            vo.setUserId(r.getUserId());
            vo.setBetAmount(r.getBetAmount());
            vo.setWashRate(r.getWashRate());
            vo.setWashAmount(r.getWashAmount());
            vo.setVipLevel(r.getVipLevel());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, p.getTotal(), p.getCurrent(), p.getSize());
    }

    public PageResult<RebateRecordVO> pageH5RebateRecords(long page, long size) {
        Long userId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(1L, page);
        long safeSize = Math.min(Math.max(1L, size), 100L);
        Page<MemberRebateRecord> p = rebateRecordMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<MemberRebateRecord>()
                        .eq(MemberRebateRecord::getBeneficiaryId, userId)
                        .orderByDesc(MemberRebateRecord::getId)
        );
        List<MemberRebateRecord> records = p.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), p.getTotal(), p.getCurrent(), p.getSize());
        }
        Map<Long, MemberBriefDTO> fromMap = memberQueryApi.batchGetMembers(
                records.stream().map(MemberRebateRecord::getFromUserId).distinct().toList()
        );
        List<RebateRecordVO> vos = records.stream().map(r -> {
            RebateRecordVO vo = new RebateRecordVO();
            vo.setId(r.getId());
            vo.setOrderNo(r.getOrderNo());
            vo.setBeneficiaryId(r.getBeneficiaryId());
            vo.setFromUserId(r.getFromUserId());
            MemberBriefDTO from = fromMap.get(r.getFromUserId());
            vo.setFromAccount(from != null ? from.getAccount() : "");
            vo.setDistance(r.getDistance());
            vo.setGameKind(r.getGameKind());
            vo.setBetAmount(r.getBetAmount());
            vo.setRebateRate(r.getRebateRate());
            vo.setRebateAmount(r.getRebateAmount());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, p.getTotal(), p.getCurrent(), p.getSize());
    }

    // ===================== 内部辅助方法 =====================

    private MemberUser requireMember(Long userId) {
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        return user;
    }

    private MemberRebateWallet ensureRebateWallet(Long userId, LocalDateTime now) {
        MemberRebateWallet wallet = rebateWalletMapper.selectById(userId);
        if (wallet != null) {
            return wallet;
        }
        MemberRebateWallet created = new MemberRebateWallet();
        created.setUserId(userId);
        created.setPendingAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        created.setTotalClaimedAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        created.setUpdateTime(now);
        try {
            rebateWalletMapper.insert(created);
            return created;
        } catch (DuplicateKeyException ex) {
            return rebateWalletMapper.selectById(userId);
        }
    }

    private MemberWashPool ensureWashPool(Long userId, LocalDateTime now) {
        MemberWashPool pool = washPoolMapper.selectById(userId);
        if (pool != null) {
            return pool;
        }
        MemberWashPool created = new MemberWashPool();
        created.setUserId(userId);
        created.setPendingBetAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        created.setTotalWashedAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        created.setUpdateTime(now);
        try {
            washPoolMapper.insert(created);
            return created;
        } catch (DuplicateKeyException ex) {
            return washPoolMapper.selectById(userId);
        }
    }

    private List<Long> findUserIdsByAccountIfPresent(String accountKeyword) {
        if (!StringUtils.hasText(accountKeyword)) {
            return null;
        }
        return memberQueryApi.findUserIdsByAccountLike(accountKeyword);
    }

    private String currentWeekKey(LocalDate date) {
        return String.format("%d-W%02d",
                date.get(IsoFields.WEEK_BASED_YEAR),
                date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    private String currentMonthKey(LocalDate date) {
        return date.format(DateTimeFormatter.ofPattern("yyyy-MM"));
    }

    private String nextOrderNo(String prefix) {
        String ts = LocalDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return prefix + ts + suffix;
    }

    private boolean isAntiSelfBrushEnabled() {
        String val = sysConfigQueryApi.getString("rebate_anti_self_brush", "1");
        return val == null || !"0".equals(val.trim());
    }

    private MemberLoginLog findLatestLoginLog(Long userId) {
        if (userId == null) {
            return null;
        }
        return memberLoginLogMapper.selectOne(
                new LambdaQueryWrapper<MemberLoginLog>()
                        .eq(MemberLoginLog::getUserId, userId)
                        .orderByDesc(MemberLoginLog::getId)
                        .last("LIMIT 1")
        );
    }

    private boolean isSameIpOrDevice(MemberLoginLog subLog, MemberLoginLog ancLog) {
        if (subLog == null || ancLog == null) {
            return false;
        }
        String subIp = subLog.getLoginIp();
        String ancIp = ancLog.getLoginIp();
        if (StringUtils.hasText(subIp) && !"unknown".equalsIgnoreCase(subIp.trim())
                && StringUtils.hasText(ancIp) && subIp.trim().equalsIgnoreCase(ancIp.trim())) {
            return true;
        }
        String subFp = subLog.getDeviceFp();
        String ancFp = ancLog.getDeviceFp();
        return StringUtils.hasText(subFp) && StringUtils.hasText(ancFp)
                && subFp.trim().equals(ancFp.trim());
    }
}
