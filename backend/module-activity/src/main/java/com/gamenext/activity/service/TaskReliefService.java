package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.ActReliefConfigVO;
import com.gamenext.activity.dto.ActTaskConfigVO;
import com.gamenext.activity.dto.H5ReliefInfoVO;
import com.gamenext.activity.dto.H5TaskItemVO;
import com.gamenext.activity.dto.ReliefConfigSaveReq;
import com.gamenext.activity.dto.TaskConfigSaveReq;
import com.gamenext.activity.entity.ActReliefConfig;
import com.gamenext.activity.entity.ActRewardClaim;
import com.gamenext.activity.entity.ActTaskClaim;
import com.gamenext.activity.entity.ActTaskConfig;
import com.gamenext.activity.mapper.ActReliefConfigMapper;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.activity.mapper.ActTaskClaimMapper;
import com.gamenext.activity.mapper.ActTaskConfigMapper;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TaskReliefService {

    public static final String ACT_RELIEF = "ACT_RELIEF";

    private final ActTaskConfigMapper taskConfigMapper;
    private final ActTaskClaimMapper taskClaimMapper;
    private final ActReliefConfigMapper reliefConfigMapper;
    private final ActRewardClaimMapper rewardClaimMapper;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;

    // ======================== 后台：任务配置 ========================

    public List<ActTaskConfigVO> listAdminTasks() {
        return taskConfigMapper.selectList(
                new LambdaQueryWrapper<ActTaskConfig>()
                        .orderByAsc(ActTaskConfig::getSortOrder)
                        .orderByAsc(ActTaskConfig::getId)
        ).stream().map(this::toTaskVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public ActTaskConfigVO createTask(TaskConfigSaveReq req) {
        String taskType = normalizeTaskType(req.getTaskType());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ActTaskConfig entity = new ActTaskConfig();
        entity.setTaskCode(req.getTaskCode().trim().toUpperCase(Locale.ROOT));
        entity.setTaskType(taskType);
        entity.setTitle(req.getTitle().trim());
        entity.setTargetBet(req.getTargetBet());
        entity.setRewardAmount(req.getRewardAmount());
        entity.setTurnoverMultiplier(req.getTurnoverMultiplier() == null ? BigDecimal.ONE : req.getTurnoverMultiplier());
        entity.setDailyBudgetLimit(req.getDailyBudgetLimit() == null ? BigDecimal.ZERO : req.getDailyBudgetLimit());
        entity.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
        entity.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        try {
            taskConfigMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "任务编码已存在: " + entity.getTaskCode());
        }
        return toTaskVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public ActTaskConfigVO updateTask(TaskConfigSaveReq req) {
        if (req.getId() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "任务ID不能为空");
        }
        ActTaskConfig entity = taskConfigMapper.selectById(req.getId());
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务配置不存在");
        }
        entity.setTaskCode(req.getTaskCode().trim().toUpperCase(Locale.ROOT));
        entity.setTaskType(normalizeTaskType(req.getTaskType()));
        entity.setTitle(req.getTitle().trim());
        entity.setTargetBet(req.getTargetBet());
        entity.setRewardAmount(req.getRewardAmount());
        if (req.getTurnoverMultiplier() != null) {
            entity.setTurnoverMultiplier(req.getTurnoverMultiplier());
        }
        if (req.getDailyBudgetLimit() != null) {
            entity.setDailyBudgetLimit(req.getDailyBudgetLimit());
        }
        if (req.getSortOrder() != null) {
            entity.setSortOrder(req.getSortOrder());
        }
        if (req.getStatus() != null) {
            entity.setStatus(req.getStatus());
        }
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            taskConfigMapper.updateById(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "任务编码已存在: " + entity.getTaskCode());
        }
        return toTaskVO(entity);
    }

    // ======================== 后台：救济金配置 ========================

    public List<ActReliefConfigVO> listAdminReliefConfigs() {
        return reliefConfigMapper.selectList(
                new LambdaQueryWrapper<ActReliefConfig>()
                        .orderByAsc(ActReliefConfig::getSortOrder)
                        .orderByAsc(ActReliefConfig::getId)
        ).stream().map(this::toReliefVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public ActReliefConfigVO updateReliefConfig(ReliefConfigSaveReq req) {
        ActReliefConfig entity = reliefConfigMapper.selectById(req.getId());
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "救济金档位不存在");
        }
        entity.setMinLossAmount(req.getMinLossAmount());
        entity.setRewardAmount(req.getRewardAmount());
        if (req.getSortOrder() != null) {
            entity.setSortOrder(req.getSortOrder());
        }
        if (req.getStatus() != null) {
            entity.setStatus(req.getStatus());
        }
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        reliefConfigMapper.updateById(entity);
        return toReliefVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public ActReliefConfigVO saveReliefConfig(ReliefConfigSaveReq req) {
        if (req.getId() != null) {
            return updateReliefConfig(req);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ActReliefConfig entity = new ActReliefConfig();
        entity.setMinLossAmount(req.getMinLossAmount());
        entity.setRewardAmount(req.getRewardAmount());
        entity.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
        entity.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        reliefConfigMapper.insert(entity);
        return toReliefVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteReliefConfig(Long id) {
        ActReliefConfig entity = reliefConfigMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "救济金档位不存在");
        }
        reliefConfigMapper.deleteById(id);
    }

    // ======================== C 端：每日/每周任务中心 ========================

    public List<H5TaskItemVO> listH5Tasks() {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String dailyKey = dailyPeriodKey(today);
        String weeklyKey = weeklyPeriodKey(today);

        BigDecimal dailyBet = safeBetBetween(userId, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        BigDecimal weeklyBet = safeBetBetween(userId, weekStart.atStartOfDay(), weekStart.plusWeeks(1).atStartOfDay());

        List<ActTaskConfig> tasks = taskConfigMapper.selectList(
                new LambdaQueryWrapper<ActTaskConfig>()
                        .eq(ActTaskConfig::getStatus, 1)
                        .orderByAsc(ActTaskConfig::getSortOrder)
                        .orderByAsc(ActTaskConfig::getId)
        );
        if (tasks.isEmpty()) {
            return List.of();
        }

        Set<String> claimedKeys = taskClaimMapper.selectList(
                new LambdaQueryWrapper<ActTaskClaim>()
                        .eq(ActTaskClaim::getUserId, userId)
                        .in(ActTaskClaim::getPeriodKey, List.of(dailyKey, weeklyKey))
        ).stream().map(c -> c.getTaskId() + "_" + c.getPeriodKey()).collect(Collectors.toSet());

        return tasks.stream().map(t -> {
            boolean isWeekly = "WEEKLY".equalsIgnoreCase(t.getTaskType());
            String pKey = isWeekly ? weeklyKey : dailyKey;
            H5TaskItemVO vo = new H5TaskItemVO();
            vo.setId(t.getId());
            vo.setTaskCode(t.getTaskCode());
            vo.setTaskType(t.getTaskType());
            vo.setTitle(t.getTitle());
            vo.setTargetBet(t.getTargetBet());
            vo.setCurrentBet(isWeekly ? weeklyBet : dailyBet);
            vo.setRewardAmount(t.getRewardAmount());
            vo.setClaimed(claimedKeys.contains(t.getId() + "_" + pKey));
            return vo;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimTask(Long taskId) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        ActTaskConfig task = taskConfigMapper.selectById(taskId);
        if (task == null || task.getStatus() == null || task.getStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在或已下线");
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        boolean isWeekly = "WEEKLY".equalsIgnoreCase(task.getTaskType());
        String periodKey = isWeekly ? weeklyPeriodKey(today) : dailyPeriodKey(today);

        LocalDateTime start = isWeekly
                ? today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay()
                : today.atStartOfDay();
        LocalDateTime end = isWeekly ? start.plusWeeks(1) : start.plusDays(1);
        BigDecimal currentBet = safeBetBetween(userId, start, end);

        if (currentBet.compareTo(task.getTargetBet()) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前有效投注未达标，还差 "
                    + task.getTargetBet().subtract(currentBet).stripTrailingZeros().toPlainString());
        }

        BigDecimal dailyBudgetLimit = task.getDailyBudgetLimit();
        if (dailyBudgetLimit != null && dailyBudgetLimit.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal todayClaimed = taskClaimMapper.sumRewardBetween(
                    task.getId(), today.atStartOfDay(), today.plusDays(1).atStartOfDay());
            if (todayClaimed == null) {
                todayClaimed = BigDecimal.ZERO;
            }
            if (todayClaimed.add(task.getRewardAmount()).compareTo(dailyBudgetLimit) > 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "今日该任务预算已发放完毕，请明日再来");
            }
        }

        String orderNo = ActivityNoGenerator.nextNo("TSK");
        ActTaskClaim claim = new ActTaskClaim();
        claim.setTaskId(task.getId());
        claim.setTaskCode(task.getTaskCode());
        claim.setUserId(userId);
        claim.setPeriodKey(periodKey);
        claim.setRewardAmount(task.getRewardAmount());
        claim.setOrderNo(orderNo);
        claim.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            taskClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "本期任务奖励已领取，请勿重复领取");
        }

        BigDecimal turnoverMultiplier = task.getTurnoverMultiplier() == null
                ? BigDecimal.ONE
                : task.getTurnoverMultiplier().max(BigDecimal.ZERO);
        walletMutationApi.creditBonus(
                userId,
                "ACT_TASK",
                orderNo,
                task.getRewardAmount(),
                turnoverMultiplier,
                "任务中心奖励：" + task.getTitle()
        );

        return Map.of(
                "taskId", task.getId(),
                "taskCode", task.getTaskCode(),
                "periodKey", periodKey,
                "rewardAmount", task.getRewardAmount(),
                "orderNo", orderNo
        );
    }

    // ======================== C 端：昨日亏损救济金 ========================

    public H5ReliefInfoVO getH5ReliefInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate yesterday = today.minusDays(1);
        String yesterdayStr = yesterday.format(DateTimeFormatter.ISO_LOCAL_DATE);

        BigDecimal yesterdayLoss = calcYesterdayNetLoss(userId, yesterday, today);
        List<ActReliefConfig> tiers = reliefConfigMapper.selectList(
                new LambdaQueryWrapper<ActReliefConfig>()
                        .eq(ActReliefConfig::getStatus, 1)
                        .orderByAsc(ActReliefConfig::getMinLossAmount)
        );
        ActReliefConfig matched = matchHighestReliefTier(yesterdayLoss, tiers);

        ActRewardClaim existing = rewardClaimMapper.selectOne(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_RELIEF)
                        .eq(ActRewardClaim::getPeriodKey, yesterdayStr)
        );

        H5ReliefInfoVO vo = new H5ReliefInfoVO();
        vo.setYesterdayLoss(yesterdayLoss);
        vo.setEligible(matched != null);
        vo.setClaimed(existing != null);
        vo.setRewardAmount(matched != null ? matched.getRewardAmount() : BigDecimal.ZERO);
        vo.setTiers(tiers.stream().map(this::toReliefVO).toList());
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimRelief() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate yesterday = today.minusDays(1);
        String yesterdayStr = yesterday.format(DateTimeFormatter.ISO_LOCAL_DATE);

        BigDecimal yesterdayLoss = calcYesterdayNetLoss(userId, yesterday, today);
        List<ActReliefConfig> tiers = reliefConfigMapper.selectList(
                new LambdaQueryWrapper<ActReliefConfig>()
                        .eq(ActReliefConfig::getStatus, 1)
                        .orderByAsc(ActReliefConfig::getMinLossAmount)
        );
        ActReliefConfig matched = matchHighestReliefTier(yesterdayLoss, tiers);
        if (matched == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "昨日净亏损未达到救济金领取门槛");
        }

        String orderNo = ActivityNoGenerator.nextNo("RLF");
        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_RELIEF);
        claim.setPeriodKey(yesterdayStr);
        claim.setGearNo(matched.getSortOrder() == null ? 1 : matched.getSortOrder());
        claim.setRewardAmount(matched.getRewardAmount());
        claim.setRewardDesc("亏损救济金(" + yesterdayStr + ")");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "今日救济金已领取，请勿重复领取");
        }

        walletMutationApi.creditBonus(
                userId,
                ACT_RELIEF,
                orderNo,
                matched.getRewardAmount(),
                BigDecimal.ONE,
                "昨日亏损救济金(" + yesterdayStr + ")"
        );

        return Map.of(
                "yesterdayLoss", yesterdayLoss,
                "rewardAmount", matched.getRewardAmount(),
                "orderNo", orderNo
        );
    }

    private BigDecimal calcYesterdayNetLoss(Long userId, LocalDate yesterday, LocalDate today) {
        LocalDateTime start = yesterday.atStartOfDay();
        LocalDateTime end = today.atStartOfDay();
        BigDecimal bet = gameStatsQueryApi.getValidBetBetween(userId, start, end);
        BigDecimal win = gameStatsQueryApi.getTotalWinBetween(userId, start, end);
        BigDecimal safeBet = bet == null ? BigDecimal.ZERO : bet;
        BigDecimal safeWin = win == null ? BigDecimal.ZERO : win;
        BigDecimal loss = safeBet.subtract(safeWin);
        return loss.compareTo(BigDecimal.ZERO) > 0 ? loss : BigDecimal.ZERO;
    }

    private ActReliefConfig matchHighestReliefTier(BigDecimal loss, List<ActReliefConfig> tiers) {
        if (loss == null || loss.compareTo(BigDecimal.ZERO) <= 0 || tiers == null || tiers.isEmpty()) {
            return null;
        }
        return tiers.stream()
                .filter(t -> loss.compareTo(t.getMinLossAmount()) >= 0)
                .max(Comparator.comparing(ActReliefConfig::getMinLossAmount))
                .orElse(null);
    }

    private BigDecimal safeBetBetween(Long userId, LocalDateTime start, LocalDateTime end) {
        BigDecimal bet = gameStatsQueryApi.getValidBetBetween(userId, start, end);
        return bet == null ? BigDecimal.ZERO : bet;
    }

    private String dailyPeriodKey(LocalDate date) {
        return date.format(DateTimeFormatter.ISO_LOCAL_DATE);
    }

    private String weeklyPeriodKey(LocalDate date) {
        WeekFields wf = WeekFields.ISO;
        int year = date.get(wf.weekBasedYear());
        int week = date.get(wf.weekOfWeekBasedYear());
        return year + "-W" + String.format("%02d", week);
    }

    private String normalizeTaskType(String taskType) {
        if (taskType == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "任务类型不能为空");
        }
        String upper = taskType.trim().toUpperCase(Locale.ROOT);
        if (!"DAILY".equals(upper) && !"WEEKLY".equals(upper)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "任务类型仅支持 DAILY 或 WEEKLY");
        }
        return upper;
    }

    private ActTaskConfigVO toTaskVO(ActTaskConfig e) {
        ActTaskConfigVO vo = new ActTaskConfigVO();
        vo.setId(e.getId());
        vo.setTaskCode(e.getTaskCode());
        vo.setTaskType(e.getTaskType());
        vo.setTitle(e.getTitle());
        vo.setTargetBet(e.getTargetBet());
        vo.setRewardAmount(e.getRewardAmount());
        vo.setTurnoverMultiplier(e.getTurnoverMultiplier() == null ? BigDecimal.ONE : e.getTurnoverMultiplier());
        vo.setDailyBudgetLimit(e.getDailyBudgetLimit() == null ? BigDecimal.ZERO : e.getDailyBudgetLimit());
        vo.setSortOrder(e.getSortOrder());
        vo.setStatus(e.getStatus());
        return vo;
    }

    private ActReliefConfigVO toReliefVO(ActReliefConfig e) {
        ActReliefConfigVO vo = new ActReliefConfigVO();
        vo.setId(e.getId());
        vo.setMinLossAmount(e.getMinLossAmount());
        vo.setRewardAmount(e.getRewardAmount());
        vo.setSortOrder(e.getSortOrder());
        vo.setStatus(e.getStatus());
        return vo;
    }
}
