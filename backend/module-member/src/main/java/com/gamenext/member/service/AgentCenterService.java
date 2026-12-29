package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgentCenterService {

    public static final String APP_STATUS_PENDING = "PENDING";
    public static final String APP_STATUS_APPROVED = "APPROVED";
    public static final String APP_STATUS_REJECTED = "REJECTED";

    public static final String REBATE_STATUS_SETTLED = "SETTLED";
    public static final String REBATE_STATUS_CARRY_OVER = "CARRY_OVER";

    private static final BigDecimal ZERO_4 = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final MemberAgentApplicationMapper applicationMapper;
    private final MemberPartnerTierMapper partnerTierMapper;
    private final MemberProfitRebateRecordMapper profitRebateMapper;
    private final MemberAgentRelationMapper agentRelationMapper;
    private final MemberRebateWalletMapper rebateWalletMapper;
    private final MemberUserMapper memberUserMapper;
    private final AgentCenterStatsMapper statsMapper;

    // ===================== H5 端：代理申请与合伙人进度 =====================

    @Transactional(rollbackFor = Exception.class)
    public MemberAgentApplication submitAgentApplication(AgentApplyReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }

        Long pendingCount = applicationMapper.selectCount(
                new LambdaQueryWrapper<MemberAgentApplication>()
                        .eq(MemberAgentApplication::getUserId, userId)
                        .eq(MemberAgentApplication::getStatus, APP_STATUS_PENDING)
        );
        if (pendingCount != null && pendingCount > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "您已有待审核的代理申请，请耐心等待");
        }

        Long approvedCount = applicationMapper.selectCount(
                new LambdaQueryWrapper<MemberAgentApplication>()
                        .eq(MemberAgentApplication::getUserId, userId)
                        .eq(MemberAgentApplication::getStatus, APP_STATUS_APPROVED)
        );
        if (approvedCount != null && approvedCount > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "您已通过高级代理审核，无需重复申请");
        }

        MemberAgentApplication app = new MemberAgentApplication();
        app.setUserId(userId);
        app.setAccount(user.getAccount());
        app.setContactInfo(req.getContactInfo().trim());
        app.setPromoPlan(req.getPromoPlan().trim());
        app.setStatus(APP_STATUS_PENDING);
        app.setAuditRemark("");
        app.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        applicationMapper.insert(app);
        return app;
    }

    public PartnerProgressVO getPartnerProgress() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }

        List<MemberAgentRelation> relations = agentRelationMapper.selectList(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getAncestorId, userId)
        );

        List<Long> directIds = relations.stream()
                .filter(r -> Integer.valueOf(1).equals(r.getDistance()))
                .map(MemberAgentRelation::getUserId)
                .distinct()
                .toList();
        List<Long> teamIds = relations.stream()
                .map(MemberAgentRelation::getUserId)
                .distinct()
                .toList();

        long activeDirectCount = 0L;
        if (!directIds.isEmpty()) {
            Map<Long, BigDecimal> directRecharge = toAmountMap(statsMapper.batchSumApprovedRecharge(directIds));
            Map<Long, BigDecimal> directBet = mergeValidBet(
                    statsMapper.batchSumUserLottery(directIds),
                    statsMapper.batchSumUserThird(directIds)
            );
            for (Long subId : directIds) {
                BigDecimal r = directRecharge.getOrDefault(subId, BigDecimal.ZERO);
                BigDecimal b = directBet.getOrDefault(subId, BigDecimal.ZERO);
                if (r.compareTo(BigDecimal.ZERO) > 0 || b.compareTo(BigDecimal.ZERO) > 0) {
                    activeDirectCount++;
                }
            }
        }

        BigDecimal teamValidBet = ZERO_4;
        if (!teamIds.isEmpty()) {
            Map<Long, BigDecimal> teamBetMap = mergeValidBet(
                    statsMapper.batchSumUserLottery(teamIds),
                    statsMapper.batchSumUserThird(teamIds)
            );
            for (BigDecimal bet : teamBetMap.values()) {
                teamValidBet = teamValidBet.add(bet);
            }
            teamValidBet = scale4(teamValidBet);
        }

        MemberAgentApplication latestApp = applicationMapper.selectOne(
                new LambdaQueryWrapper<MemberAgentApplication>()
                        .eq(MemberAgentApplication::getUserId, userId)
                        .orderByDesc(MemberAgentApplication::getId)
                        .last("LIMIT 1")
        );

        List<MemberPartnerTier> enabledTiers = partnerTierMapper.selectList(
                new LambdaQueryWrapper<MemberPartnerTier>()
                        .eq(MemberPartnerTier::getStatus, 1)
                        .orderByAsc(MemberPartnerTier::getSortOrder)
                        .orderByAsc(MemberPartnerTier::getId)
        );

        List<PartnerProgressVO.PartnerTierItem> tierItems = new ArrayList<>();
        for (MemberPartnerTier tier : enabledTiers) {
            int minMembers = tier.getMinActiveMembers() == null ? 0 : tier.getMinActiveMembers();
            BigDecimal minBet = scale4(tier.getMinTeamBet());
            boolean reached = activeDirectCount >= minMembers && teamValidBet.compareTo(minBet) >= 0;

            PartnerProgressVO.PartnerTierItem item = new PartnerProgressVO.PartnerTierItem();
            item.setId(tier.getId());
            item.setTierName(tier.getTierName());
            item.setMinActiveMembers(minMembers);
            item.setMinTeamBet(minBet);
            item.setBonusAmount(scale4(tier.getBonusAmount()));
            item.setSortOrder(tier.getSortOrder());
            item.setReached(reached);
            tierItems.add(item);
        }

        PartnerProgressVO vo = new PartnerProgressVO();
        vo.setDirectCount(directIds.size());
        vo.setActiveDirectCount(activeDirectCount);
        vo.setTeamValidBet(teamValidBet);
        vo.setLatestApplication(latestApp);
        vo.setTiers(tierItems);
        return vo;
    }

    // ===================== 管理端：代理申请审核 =====================

    public PageResult<MemberAgentApplication> pageAgentApplications(AgentApplicationQuery query) {
        String normStatus = StringUtils.hasText(query.getStatus()) ? query.getStatus().trim().toUpperCase() : null;
        String normAccount = StringUtils.hasText(query.getAccount()) ? query.getAccount().trim() : null;

        Page<MemberAgentApplication> page = applicationMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MemberAgentApplication>()
                        .eq(normStatus != null, MemberAgentApplication::getStatus, normStatus)
                        .like(normAccount != null, MemberAgentApplication::getAccount, normAccount)
                        .orderByDesc(MemberAgentApplication::getId)
        );
        return PageResult.of(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditAgentApplication(Long id, AgentApplicationAuditReq req) {
        MemberAgentApplication existing = applicationMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "代理申请记录不存在");
        }
        if (!APP_STATUS_PENDING.equals(existing.getStatus())) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该申请已审核处理，请勿重复操作");
        }

        String action = req.getAction().trim().toUpperCase();
        String targetStatus;
        if ("APPROVE".equals(action)) {
            targetStatus = APP_STATUS_APPROVED;
        } else if ("REJECT".equals(action)) {
            targetStatus = APP_STATUS_REJECTED;
        } else {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的审核动作，仅支持 APPROVE 或 REJECT");
        }

        String auditBy = SecurityUtils.getCurrentAccount();
        String auditRemark = req.getAuditRemark() == null ? "" : req.getAuditRemark().trim();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = applicationMapper.auditPending(id, targetStatus, auditBy, auditRemark, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该申请状态已变更，请刷新后重试");
        }
    }

    // ===================== 管理端：团队合伙人阶梯配置 =====================

    public List<MemberPartnerTier> listPartnerTiers() {
        return partnerTierMapper.selectList(
                new LambdaQueryWrapper<MemberPartnerTier>()
                        .orderByAsc(MemberPartnerTier::getSortOrder)
                        .orderByAsc(MemberPartnerTier::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long savePartnerTier(PartnerTierSaveReq req) {
        if (req.getId() != null) {
            MemberPartnerTier existing = partnerTierMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "合伙人阶梯不存在");
            }
            existing.setTierName(req.getTierName().trim());
            existing.setMinActiveMembers(req.getMinActiveMembers());
            existing.setMinTeamBet(scale4(req.getMinTeamBet()));
            existing.setBonusAmount(scale4(req.getBonusAmount()));
            existing.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
            existing.setStatus(req.getStatus() == null ? 1 : req.getStatus());
            partnerTierMapper.updateById(existing);
            return existing.getId();
        }

        MemberPartnerTier tier = new MemberPartnerTier();
        tier.setTierName(req.getTierName().trim());
        tier.setMinActiveMembers(req.getMinActiveMembers());
        tier.setMinTeamBet(scale4(req.getMinTeamBet()));
        tier.setBonusAmount(scale4(req.getBonusAmount()));
        tier.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
        tier.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        tier.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        partnerTierMapper.insert(tier);
        return tier.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePartnerTier(Long id) {
        int deleted = partnerTierMapper.deleteById(id);
        if (deleted == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "合伙人阶梯不存在");
        }
    }

    // ===================== 管理端：净负盈利返佣台账与结算 =====================

    public PageResult<ProfitRebateRecordVO> pageProfitRebates(ProfitRebateQuery query) {
        String normPeriod = StringUtils.hasText(query.getPeriodKey()) ? query.getPeriodKey().trim() : null;
        Page<MemberProfitRebateRecord> page = profitRebateMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MemberProfitRebateRecord>()
                        .eq(normPeriod != null, MemberProfitRebateRecord::getPeriodKey, normPeriod)
                        .eq(query.getAgentUserId() != null, MemberProfitRebateRecord::getAgentUserId, query.getAgentUserId())
                        .orderByDesc(MemberProfitRebateRecord::getId)
        );
        List<MemberProfitRebateRecord> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Set<Long> agentIds = records.stream().map(MemberProfitRebateRecord::getAgentUserId).collect(Collectors.toSet());
        Map<Long, String> accountMap = memberUserMapper.selectBatchIds(agentIds).stream()
                .collect(Collectors.toMap(MemberUser::getId, MemberUser::getAccount, (a, b) -> a));

        List<ProfitRebateRecordVO> vos = records.stream().map(r -> {
            ProfitRebateRecordVO vo = new ProfitRebateRecordVO();
            vo.setId(r.getId());
            vo.setPeriodKey(r.getPeriodKey());
            vo.setAgentUserId(r.getAgentUserId());
            vo.setAgentAccount(accountMap.getOrDefault(r.getAgentUserId(), ""));
            vo.setTeamBet(r.getTeamBet());
            vo.setTeamWin(r.getTeamWin());
            vo.setNetProfitLoss(r.getNetProfitLoss());
            vo.setCarryOverPrev(r.getCarryOverPrev());
            vo.setRebateRate(r.getRebateRate());
            vo.setRebateAmount(r.getRebateAmount());
            vo.setStatus(r.getStatus());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public ProfitRebateSettleResp settleProfitRebates(ProfitRebateSettleReq req) {
        String periodKey = req.getPeriodKey().trim();
        YearMonth ym;
        try {
            ym = YearMonth.parse(periodKey);
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "结算周期格式错误，须为 yyyy-MM");
        }
        String normalizedPeriod = ym.toString();
        String prevPeriodKey = ym.minusMonths(1).toString();
        BigDecimal rebateRate = req.getRebateRate().setScale(4, RoundingMode.HALF_UP);
        boolean dryRun = Boolean.TRUE.equals(req.getDryRun());

        LocalDateTime periodStart = ym.atDay(1).atStartOfDay();
        LocalDateTime periodEnd = ym.plusMonths(1).atDay(1).atStartOfDay();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        List<Long> agentIds = statsMapper.listDirectAgentIds();
        Map<Long, String> accountMap = agentIds.isEmpty()
                ? Map.of()
                : memberUserMapper.selectBatchIds(agentIds).stream()
                        .collect(Collectors.toMap(MemberUser::getId, MemberUser::getAccount, (a, b) -> a));

        int settledCount = 0;
        int carryOverCount = 0;
        int skippedCount = 0;
        BigDecimal totalRebateAmount = ZERO_4;
        List<ProfitRebateSettleResp.SettleItem> items = new ArrayList<>();

        for (Long agentId : agentIds) {
            MemberProfitRebateRecord existing = profitRebateMapper.selectOne(
                    new LambdaQueryWrapper<MemberProfitRebateRecord>()
                            .eq(MemberProfitRebateRecord::getPeriodKey, normalizedPeriod)
                            .eq(MemberProfitRebateRecord::getAgentUserId, agentId)
                            .last("LIMIT 1")
            );
            if (existing != null) {
                skippedCount++;
                ProfitRebateSettleResp.SettleItem item = new ProfitRebateSettleResp.SettleItem();
                item.setAgentUserId(agentId);
                item.setAgentAccount(accountMap.getOrDefault(agentId, ""));
                item.setTeamBet(existing.getTeamBet());
                item.setTeamWin(existing.getTeamWin());
                item.setNetProfitLoss(existing.getNetProfitLoss());
                item.setCarryOverPrev(existing.getCarryOverPrev());
                item.setEffectiveProfit(scale4(existing.getNetProfitLoss()).add(scale4(existing.getCarryOverPrev())));
                item.setRebateRate(existing.getRebateRate());
                item.setRebateAmount(existing.getRebateAmount());
                item.setStatus(existing.getStatus());
                item.setAlreadySettled(true);
                items.add(item);
                continue;
            }

            AgentCenterStatsMapper.BetWinRow lottery = statsMapper.sumDirectTeamLotteryBetween(agentId, periodStart, periodEnd);
            AgentCenterStatsMapper.BetWinRow third = statsMapper.sumDirectTeamThirdBetween(agentId, periodStart, periodEnd);
            BigDecimal teamBet = scale4(safeBet(lottery).add(safeBet(third)));
            BigDecimal teamWin = scale4(safeWin(lottery).add(safeWin(third)));
            BigDecimal netProfitLoss = scale4(teamBet.subtract(teamWin));

            // 读取上期（优先紧邻上期，否则最近一期历史记录）CARRY_OVER 负盈利结转
            MemberProfitRebateRecord prevRecord = profitRebateMapper.selectOne(
                    new LambdaQueryWrapper<MemberProfitRebateRecord>()
                            .eq(MemberProfitRebateRecord::getAgentUserId, agentId)
                            .lt(MemberProfitRebateRecord::getPeriodKey, normalizedPeriod)
                            .orderByDesc(MemberProfitRebateRecord::getPeriodKey)
                            .last("LIMIT 1")
            );
            BigDecimal carryOverPrev = ZERO_4;
            if (prevRecord != null && REBATE_STATUS_CARRY_OVER.equals(prevRecord.getStatus())) {
                BigDecimal prevEffective = scale4(prevRecord.getNetProfitLoss()).add(scale4(prevRecord.getCarryOverPrev()));
                if (prevEffective.compareTo(BigDecimal.ZERO) < 0) {
                    carryOverPrev = prevEffective;
                }
            }

            // 本周期无投注、无派彩、无历史结转时跳过，避免生成空白台账
            if (teamBet.compareTo(BigDecimal.ZERO) == 0
                    && teamWin.compareTo(BigDecimal.ZERO) == 0
                    && carryOverPrev.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }

            BigDecimal effectiveProfit = scale4(netProfitLoss.add(carryOverPrev));
            boolean isPositive = effectiveProfit.compareTo(BigDecimal.ZERO) > 0;
            BigDecimal rebateAmount = isPositive
                    ? effectiveProfit.multiply(rebateRate).setScale(4, RoundingMode.HALF_UP)
                    : ZERO_4;
            String status = (isPositive && rebateAmount.compareTo(BigDecimal.ZERO) > 0)
                    ? REBATE_STATUS_SETTLED
                    : REBATE_STATUS_CARRY_OVER;

            if (!dryRun) {
                MemberProfitRebateRecord record = new MemberProfitRebateRecord();
                record.setPeriodKey(normalizedPeriod);
                record.setAgentUserId(agentId);
                record.setTeamBet(teamBet);
                record.setTeamWin(teamWin);
                record.setNetProfitLoss(netProfitLoss);
                record.setCarryOverPrev(carryOverPrev);
                record.setRebateRate(rebateRate);
                record.setRebateAmount(rebateAmount);
                record.setStatus(status);
                record.setCreateTime(now);
                try {
                    profitRebateMapper.insert(record);
                } catch (DuplicateKeyException ex) {
                    skippedCount++;
                    continue;
                }

                if (REBATE_STATUS_SETTLED.equals(status) && rebateAmount.compareTo(BigDecimal.ZERO) > 0) {
                    ensureRebateWallet(agentId, now);
                    rebateWalletMapper.addPendingAmount(agentId, rebateAmount, now);
                }
            }

            if (REBATE_STATUS_SETTLED.equals(status)) {
                settledCount++;
                totalRebateAmount = totalRebateAmount.add(rebateAmount);
            } else {
                carryOverCount++;
            }

            ProfitRebateSettleResp.SettleItem item = new ProfitRebateSettleResp.SettleItem();
            item.setAgentUserId(agentId);
            item.setAgentAccount(accountMap.getOrDefault(agentId, ""));
            item.setTeamBet(teamBet);
            item.setTeamWin(teamWin);
            item.setNetProfitLoss(netProfitLoss);
            item.setCarryOverPrev(carryOverPrev);
            item.setEffectiveProfit(effectiveProfit);
            item.setRebateRate(rebateRate);
            item.setRebateAmount(rebateAmount);
            item.setStatus(status);
            item.setAlreadySettled(false);
            items.add(item);
        }

        ProfitRebateSettleResp resp = new ProfitRebateSettleResp();
        resp.setPeriodKey(normalizedPeriod);
        resp.setPrevPeriodKey(prevPeriodKey);
        resp.setRebateRate(rebateRate);
        resp.setDryRun(dryRun);
        resp.setSettledCount(settledCount);
        resp.setCarryOverCount(carryOverCount);
        resp.setSkippedCount(skippedCount);
        resp.setTotalRebateAmount(scale4(totalRebateAmount));
        resp.setItems(items);
        return resp;
    }

    // ===================== 管理端：代理直属穿透查询 =====================

    public AgentDirectQueryVO directQuery(String account, Long userId) {
        MemberUser agent;
        if (userId != null && userId > 0) {
            agent = memberUserMapper.selectById(userId);
        } else if (StringUtils.hasText(account)) {
            agent = memberUserMapper.selectOne(
                    new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getAccount, account.trim())
            );
        } else {
            throw new BizException(ErrorCode.PARAM_ERROR, "请提供代理账号或会员ID");
        }
        if (agent == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "未找到对应代理会员");
        }

        Long agentId = agent.getId();
        List<MemberAgentRelation> relations = agentRelationMapper.selectList(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getAncestorId, agentId)
        );
        List<Long> directIds = relations.stream()
                .filter(r -> Integer.valueOf(1).equals(r.getDistance()))
                .map(MemberAgentRelation::getUserId)
                .distinct()
                .toList();
        List<Long> teamIds = relations.stream()
                .map(MemberAgentRelation::getUserId)
                .distinct()
                .toList();

        BigDecimal totalRecharge = ZERO_4;
        BigDecimal totalWithdraw = ZERO_4;
        BigDecimal totalValidBet = ZERO_4;
        BigDecimal totalWinAmount = ZERO_4;
        List<AgentDirectQueryVO.DirectMemberItemVO> directMembers = new ArrayList<>();

        if (!teamIds.isEmpty()) {
            Map<Long, BigDecimal> rechargeMap = toAmountMap(statsMapper.batchSumApprovedRecharge(teamIds));
            Map<Long, BigDecimal> withdrawMap = toAmountMap(statsMapper.batchSumApprovedWithdraw(teamIds));
            Map<Long, BigDecimal> validBetMap = new HashMap<>();
            Map<Long, BigDecimal> winMap = new HashMap<>();
            accumulateBetWin(statsMapper.batchSumUserLottery(teamIds), validBetMap, winMap);
            accumulateBetWin(statsMapper.batchSumUserThird(teamIds), validBetMap, winMap);

            for (Long uid : teamIds) {
                totalRecharge = totalRecharge.add(rechargeMap.getOrDefault(uid, BigDecimal.ZERO));
                totalWithdraw = totalWithdraw.add(withdrawMap.getOrDefault(uid, BigDecimal.ZERO));
                totalValidBet = totalValidBet.add(validBetMap.getOrDefault(uid, BigDecimal.ZERO));
                totalWinAmount = totalWinAmount.add(winMap.getOrDefault(uid, BigDecimal.ZERO));
            }

            if (!directIds.isEmpty()) {
                Map<Long, MemberUser> userMap = memberUserMapper.selectBatchIds(directIds).stream()
                        .collect(Collectors.toMap(MemberUser::getId, u -> u, (a, b) -> a));
                for (Long subId : directIds) {
                    MemberUser sub = userMap.get(subId);
                    BigDecimal r = scale4(rechargeMap.getOrDefault(subId, BigDecimal.ZERO));
                    BigDecimal w = scale4(withdrawMap.getOrDefault(subId, BigDecimal.ZERO));
                    BigDecimal b = scale4(validBetMap.getOrDefault(subId, BigDecimal.ZERO));
                    BigDecimal win = scale4(winMap.getOrDefault(subId, BigDecimal.ZERO));

                    AgentDirectQueryVO.DirectMemberItemVO item = new AgentDirectQueryVO.DirectMemberItemVO();
                    item.setUserId(subId);
                    item.setAccount(sub != null ? sub.getAccount() : "");
                    item.setNickname(sub != null ? sub.getNickname() : "");
                    item.setVipLevel(sub != null && sub.getVipLevel() != null ? sub.getVipLevel() : 0);
                    item.setTotalRecharge(r);
                    item.setTotalWithdraw(w);
                    item.setTotalValidBet(b);
                    item.setTotalWinAmount(win);
                    item.setNetProfitLoss(scale4(b.subtract(win)));
                    item.setCreateTime(sub != null ? sub.getCreateTime() : null);
                    directMembers.add(item);
                }
                directMembers.sort(Comparator.comparing(AgentDirectQueryVO.DirectMemberItemVO::getTotalValidBet, Comparator.reverseOrder())
                        .thenComparing(AgentDirectQueryVO.DirectMemberItemVO::getTotalRecharge, Comparator.reverseOrder()));
            }
        }

        BigDecimal turnoverRebate = scale4(statsMapper.sumTurnoverRebateByAgent(agentId));
        BigDecimal profitRebate = scale4(statsMapper.sumProfitRebateByAgent(agentId));
        MemberRebateWallet wallet = rebateWalletMapper.selectById(agentId);

        AgentDirectQueryVO vo = new AgentDirectQueryVO();
        vo.setAgentUserId(agentId);
        vo.setAgentAccount(agent.getAccount());
        vo.setInviteCode(agent.getInviteCode());
        vo.setVipLevel(agent.getVipLevel() == null ? 0 : agent.getVipLevel());
        vo.setDirectCount(directIds.size());
        vo.setTeamCount(teamIds.size());
        vo.setTotalRecharge(scale4(totalRecharge));
        vo.setTotalWithdraw(scale4(totalWithdraw));
        vo.setTotalValidBet(scale4(totalValidBet));
        vo.setTotalWinAmount(scale4(totalWinAmount));
        vo.setNetProfitLoss(scale4(totalValidBet.subtract(totalWinAmount)));
        vo.setTurnoverRebate(turnoverRebate);
        vo.setProfitRebate(profitRebate);
        vo.setTotalEarnedRebate(scale4(turnoverRebate.add(profitRebate)));
        vo.setPendingRebate(wallet == null ? ZERO_4 : scale4(wallet.getPendingAmount()));
        vo.setTotalClaimedRebate(wallet == null ? ZERO_4 : scale4(wallet.getTotalClaimedAmount()));
        vo.setDirectMembers(directMembers);
        return vo;
    }

    // ===================== 内部辅助方法 =====================

    private MemberRebateWallet ensureRebateWallet(Long userId, LocalDateTime now) {
        MemberRebateWallet wallet = rebateWalletMapper.selectById(userId);
        if (wallet != null) {
            return wallet;
        }
        MemberRebateWallet created = new MemberRebateWallet();
        created.setUserId(userId);
        created.setPendingAmount(ZERO_4);
        created.setTotalClaimedAmount(ZERO_4);
        created.setUpdateTime(now);
        try {
            rebateWalletMapper.insert(created);
            return created;
        } catch (DuplicateKeyException ex) {
            return rebateWalletMapper.selectById(userId);
        }
    }

    private BigDecimal scale4(BigDecimal val) {
        return (val == null ? BigDecimal.ZERO : val).setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal safeBet(AgentCenterStatsMapper.BetWinRow row) {
        return row != null && row.getValidBet() != null ? row.getValidBet() : BigDecimal.ZERO;
    }

    private BigDecimal safeWin(AgentCenterStatsMapper.BetWinRow row) {
        return row != null && row.getWinAmount() != null ? row.getWinAmount() : BigDecimal.ZERO;
    }

    private Map<Long, BigDecimal> toAmountMap(List<AgentCenterStatsMapper.UserAmountRow> rows) {
        Map<Long, BigDecimal> map = new HashMap<>();
        if (rows == null) {
            return map;
        }
        for (AgentCenterStatsMapper.UserAmountRow row : rows) {
            if (row != null && row.getUserId() != null) {
                map.put(row.getUserId(), row.getTotalAmount() == null ? BigDecimal.ZERO : row.getTotalAmount());
            }
        }
        return map;
    }

    private Map<Long, BigDecimal> mergeValidBet(List<AgentCenterStatsMapper.UserBetWinRow> lotteryRows,
                                                List<AgentCenterStatsMapper.UserBetWinRow> thirdRows) {
        Map<Long, BigDecimal> map = new HashMap<>();
        if (lotteryRows != null) {
            for (AgentCenterStatsMapper.UserBetWinRow r : lotteryRows) {
                if (r != null && r.getUserId() != null) {
                    map.merge(r.getUserId(), r.getValidBet() == null ? BigDecimal.ZERO : r.getValidBet(), BigDecimal::add);
                }
            }
        }
        if (thirdRows != null) {
            for (AgentCenterStatsMapper.UserBetWinRow r : thirdRows) {
                if (r != null && r.getUserId() != null) {
                    map.merge(r.getUserId(), r.getValidBet() == null ? BigDecimal.ZERO : r.getValidBet(), BigDecimal::add);
                }
            }
        }
        return map;
    }

    private void accumulateBetWin(List<AgentCenterStatsMapper.UserBetWinRow> rows,
                                  Map<Long, BigDecimal> validBetMap,
                                  Map<Long, BigDecimal> winMap) {
        if (rows == null) {
            return;
        }
        for (AgentCenterStatsMapper.UserBetWinRow r : rows) {
            if (r != null && r.getUserId() != null) {
                validBetMap.merge(r.getUserId(), r.getValidBet() == null ? BigDecimal.ZERO : r.getValidBet(), BigDecimal::add);
                winMap.merge(r.getUserId(), r.getWinAmount() == null ? BigDecimal.ZERO : r.getWinAmount(), BigDecimal::add);
            }
        }
    }
}
