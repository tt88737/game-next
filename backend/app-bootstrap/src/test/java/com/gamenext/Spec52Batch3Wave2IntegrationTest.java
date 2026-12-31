package com.gamenext;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.FirstLossBackConfigDTO;
import com.gamenext.activity.entity.ActMakeupCardLog;
import com.gamenext.activity.entity.ActRewardClaim;
import com.gamenext.activity.entity.MallScoreAccount;
import com.gamenext.activity.mapper.ActMakeupCardLogMapper;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.activity.mapper.MallScoreAccountMapper;
import com.gamenext.activity.service.ActivityService;
import com.gamenext.activity.service.FirstRechargeLossBackService;
import com.gamenext.activity.service.MakeupCardService;
import com.gamenext.common.api.MakeupCardApi;
import com.gamenext.common.api.WalletInitApi;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.security.LoginUser;
import com.gamenext.finance.dto.ChannelCircuitConfigDTO;
import com.gamenext.finance.dto.WithdrawBatchActionReq;
import com.gamenext.finance.dto.WithdrawCreateReq;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.entity.FinanceRechargeOrder;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.entity.FinanceWithdrawOrder;
import com.gamenext.finance.mapper.FinancePayChannelMapper;
import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import com.gamenext.finance.mapper.FinanceWithdrawOrderMapper;
import com.gamenext.finance.service.FinancePayChannelHealthJob;
import com.gamenext.finance.service.FinancePayChannelService;
import com.gamenext.finance.service.FinanceWithdrawService;
import com.gamenext.game.entity.GameLotteryBet;
import com.gamenext.game.mapper.GameLotteryBetMapper;
import com.gamenext.member.dto.MemberBatchActionReq;
import com.gamenext.member.dto.MemberBlacklistCreateReq;
import com.gamenext.member.entity.MemberBankCard;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberBankCardMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import com.gamenext.member.service.MemberRiskService;
import com.gamenext.member.service.MemberService;
import com.gamenext.report.dto.DashboardReportVO;
import com.gamenext.report.dto.PendingCountsVO;
import com.gamenext.report.service.ReportService;
import com.gamenext.system.dto.AgentMentorConfigDTO;
import com.gamenext.system.service.AgentMentorConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class Spec52Batch3Wave2IntegrationTest {

    @Autowired private MemberUserMapper memberUserMapper;
    @Autowired private MemberBankCardMapper memberBankCardMapper;
    @Autowired private WalletInitApi walletInitApi;
    @Autowired private FinanceWalletMapper walletMapper;
    @Autowired private FinanceRechargeOrderMapper rechargeOrderMapper;
    @Autowired private FinanceWithdrawOrderMapper withdrawOrderMapper;
    @Autowired private FinanceWithdrawService withdrawService;
    @Autowired private FinancePayChannelMapper payChannelMapper;
    @Autowired private FinancePayChannelService payChannelService;
    @Autowired private FinancePayChannelHealthJob channelHealthJob;
    @Autowired private MemberService memberService;
    @Autowired private MemberRiskService memberRiskService;
    @Autowired private ReportService reportService;
    @Autowired private MakeupCardService makeupCardService;
    @Autowired private MakeupCardApi makeupCardApi;
    @Autowired private ActMakeupCardLogMapper makeupCardLogMapper;
    @Autowired private ActRewardClaimMapper rewardClaimMapper;
    @Autowired private MallScoreAccountMapper scoreAccountMapper;
    @Autowired private ActivityService activityService;
    @Autowired private FirstRechargeLossBackService firstLossBackService;
    @Autowired private GameLotteryBetMapper lotteryBetMapper;
    @Autowired private AgentMentorConfigService agentMentorConfigService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void mockAdmin() {
        LoginUser admin = new LoginUser(1L, "admin", LoginUser.TYPE_ADMIN, List.of("ADMIN", "SUPER_ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_SUPER_ADMIN")))
        );
    }

    private void mockH5User(Long userId, String account) {
        LoginUser user = new LoginUser(userId, account, LoginUser.TYPE_H5, List.of("USER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null,
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );
    }

    private MemberUser createMember(String prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        MemberUser u = new MemberUser();
        u.setAccount(prefix + "_" + suffix);
        u.setPasswordHash("hash");
        u.setNickname(u.getAccount());
        u.setStatus(1);
        u.setInviteCode(suffix.toUpperCase());
        u.setVipLevel(0);
        u.setVipExp(0L);
        u.setIsTest(0);
        u.setGroupId(1L);
        u.setMakeupCards(0);
        u.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        u.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.insert(u);
        walletInitApi.initWallet(u.getId());
        return u;
    }

    @Test
    void withdrawBatchShouldRejectApproveAndPayoutAndOver100Limit() {
        mockAdmin();
        WithdrawBatchActionReq approveReq = new WithdrawBatchActionReq();
        approveReq.setIds(List.of(1L));
        approveReq.setAction("APPROVE");
        assertThrows(BizException.class, () -> withdrawService.batchAction(approveReq));

        WithdrawBatchActionReq payoutReq = new WithdrawBatchActionReq();
        payoutReq.setIds(List.of(1L));
        payoutReq.setAction("PAYOUT");
        assertThrows(BizException.class, () -> withdrawService.batchAction(payoutReq));

        MemberBatchActionReq tooMany = new MemberBatchActionReq();
        tooMany.setIds(LongStream.rangeClosed(1, 101).boxed().toList());
        tooMany.setAction("FREEZE");
        assertThrows(BizException.class, () -> memberService.batchMemberAction(tooMany));
    }

    @Test
    void pendingCountsAndDashboardShouldIncludeCircuitOpenChannels() {
        mockAdmin();
        FinancePayChannel ch = new FinancePayChannel();
        String code = "CIR_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        ch.setChannelCode(code);
        ch.setChannelName("熔断测试通道");
        ch.setChannelType("FAST");
        ch.setBizScene("RECHARGE");
        ch.setGatewayCode("OFFLINE");
        ch.setCurrency("CNY");
        ch.setMinAmount(new BigDecimal("10"));
        ch.setMaxAmount(new BigDecimal("10000"));
        ch.setBonusRate(BigDecimal.ZERO);
        ch.setWeight(100);
        ch.setFailThreshold(5);
        ch.setConsecutiveFails(5);
        ch.setCircuitOpenUntil(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(20));
        ch.setSortOrder(1);
        ch.setStatus(1);
        ch.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        ch.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        payChannelMapper.insert(ch);

        PendingCountsVO counts = reportService.getPendingCounts();
        assertTrue(counts.getCircuitOpenChannelCount() >= 1);
        assertTrue(counts.getPollIntervalSeconds() >= 10 && counts.getPollIntervalSeconds() <= 300);
        assertNotNull(counts.getServerTime());

        DashboardReportVO dashboard = reportService.getDashboard(true);
        assertTrue(dashboard.getCircuitOpenChannelCount() >= 1);
    }

    @Test
    void makeupCardShouldGrantIdempotentlyConsumeFirstAndRollbackOnDuplicate() {
        MemberUser u = createMember("mkp");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        String orderNo = "RCG_" + UUID.randomUUID().toString().substring(0, 8);
        assertTrue(makeupCardService.grantCardOnRecharge(u.getId(), orderNo, new BigDecimal("500.00"), now));
        // 相同单号重放 -> 幂等跳过，余额仍为 1
        assertFalse(makeupCardService.grantCardOnRecharge(u.getId(), orderNo, new BigDecimal("500.00"), now));
        assertEquals(1, makeupCardApi.getCardBalance(u.getId()));

        // 当日第 2 笔达标充值 -> 超出 daily_limit=1 不再发放
        assertFalse(makeupCardService.grantCardOnRecharge(u.getId(), orderNo + "_2", new BigDecimal("500.00"), now));
        assertEquals(1, makeupCardApi.getCardBalance(u.getId()));

        // 准备一点积分以验证优先扣卡不扣积分
        MallScoreAccount score = new MallScoreAccount();
        score.setUserId(u.getId());
        score.setScore(100L);
        score.setTotalEarned(100L);
        score.setUpdateTime(now);
        scoreAccountMapper.insert(score);

        mockH5User(u.getId(), u.getAccount());
        Map<String, Object> info = activityService.getCheckInInfo();
        assertEquals(1, info.get("makeupCards"));
        assertEquals(1L, info.get("makeupCardGrantedToday"));

        // 第 1 次补签：优先扣补签卡，不扣积分，返回 remainingMakeupCards = 0
        Map<String, Object> res1 = activityService.makeupCheckIn();
        assertEquals(true, res1.get("usedMakeupCard"));
        assertEquals(0L, res1.get("scoreCost"));
        assertEquals(0, res1.get("remainingMakeupCards"));
        assertEquals(0, makeupCardApi.getCardBalance(u.getId()));
        assertEquals(100L, scoreAccountMapper.selectById(u.getId()).getScore());

        // 再赠 1 张补签卡后重复发起今日补签：应被拦截且卡不误扣
        makeupCardApi.incrementCards(u.getId(), 1);
        assertThrows(BizException.class, () -> activityService.makeupCheckIn());
        assertEquals(1, makeupCardApi.getCardBalance(u.getId()));

        long giftLogCount = makeupCardLogMapper.selectCount(new LambdaQueryWrapper<ActMakeupCardLog>()
                .eq(ActMakeupCardLog::getUserId, u.getId())
                .eq(ActMakeupCardLog::getBizType, ActMakeupCardLog.BIZ_RECHARGE_GIFT));
        assertEquals(1L, giftLogCount);
    }

    @Test
    void makeupCardGrantShouldNotExceedDailyLimitUnderConcurrentDifferentOrders() throws Exception {
        MemberUser u = createMember("mkpc");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger grantedCount = new AtomicInteger(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(() -> {
                try {
                    startGate.await();
                    if (makeupCardService.grantCardOnRecharge(u.getId(), "CONC_A_" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("500.00"), now)) {
                        grantedCount.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            Future<?> f2 = pool.submit(() -> {
                try {
                    startGate.await();
                    if (makeupCardService.grantCardOnRecharge(u.getId(), "CONC_B_" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("500.00"), now)) {
                        grantedCount.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            startGate.countDown();
            f1.get();
            f2.get();
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, grantedCount.get());
        assertEquals(1, makeupCardApi.getCardBalance(u.getId()));
    }

    @Test
    void firstLossBackAutoPayoutShouldUseConfiguredTurnoverAndBeIdempotent() {
        mockAdmin();
        FirstLossBackConfigDTO cfg = FirstLossBackConfigDTO.builder()
                .enabled(true)
                .rate(new BigDecimal("0.10"))
                .maxAmount(new BigDecimal("188.00"))
                .minRecharge(new BigDecimal("100.00"))
                .minLoss(new BigDecimal("50.00"))
                .turnoverMultiplier(new BigDecimal("3.00"))
                .autoPayoutEnabled(true)
                .build();
        FirstLossBackConfigDTO saved = firstLossBackService.updateConfig(cfg);
        assertEquals(0, new BigDecimal("3.00").compareTo(saved.getTurnoverMultiplier()));

        MemberUser u = createMember("flb");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime firstTime = now.minusHours(30);

        FinanceRechargeOrder r = new FinanceRechargeOrder();
        r.setOrderNo("RCGFLB" + UUID.randomUUID().toString().substring(0, 6));
        r.setUserId(u.getId());
        r.setAmount(new BigDecimal("200.00"));
        r.setChannelName("TEST");
        r.setStatus(1);
        r.setAuditTime(firstTime);
        r.setCreateTime(firstTime);
        rechargeOrderMapper.insert(r);

        GameLotteryBet bet = new GameLotteryBet();
        bet.setOrderNo("BETFLB" + UUID.randomUUID().toString().substring(0, 6));
        bet.setUserId(u.getId());
        bet.setGameKind("PK10");
        bet.setRoomCode("FAST");
        bet.setIssueNo("20261231001");
        bet.setPlayCode("BIG");
        bet.setBetContent("BIG");
        bet.setBetAmount(new BigDecimal("200.00"));
        bet.setFeeAmount(BigDecimal.ZERO);
        bet.setRealBetAmount(new BigDecimal("200.00"));
        bet.setOdds(new BigDecimal("1.98"));
        bet.setWinAmount(BigDecimal.ZERO);
        bet.setStatus(GameLotteryBet.STATUS_LOSE);
        bet.setCreateTime(firstTime.plusHours(1));
        bet.setSettleTime(firstTime.plusHours(1));
        lotteryBetMapper.insert(bet);

        Map<String, Object> run1 = firstLossBackService.runAutoPayout(now, true);
        assertTrue(((Number) run1.get("paidCount")).intValue() >= 1);

        FinanceWallet wallet = walletMapper.selectById(u.getId());
        // 亏损 200 * 0.10 = 20.00，打码倍数 3.00 -> requiredTurnover = 60.00
        assertEquals(0, new BigDecimal("20.00").compareTo(wallet.getBalance()));
        assertEquals(0, new BigDecimal("60.00").compareTo(wallet.getRequiredTurnover()));

        // 二次运行幂等，不重复派发
        firstLossBackService.runAutoPayout(now, true);
        long claimCnt = rewardClaimMapper.selectCount(new LambdaQueryWrapper<ActRewardClaim>()
                .eq(ActRewardClaim::getUserId, u.getId())
                .eq(ActRewardClaim::getActType, FirstRechargeLossBackService.ACT_CODE_FIRST_LOSS_BACK));
        assertEquals(1L, claimCnt);
        assertEquals(0, new BigDecimal("20.00").compareTo(walletMapper.selectById(u.getId()).getBalance()));
    }

    @Test
    void channelHealthJobShouldDegradeOnLowRateRestoreOnResetAndGracefullyDegradeTg() {
        mockAdmin();
        payChannelService.updateCircuitConfig(ChannelCircuitConfigDTO.builder()
                .enabled(true)
                .minRate(new BigDecimal("60.00"))
                .minSamples(10)
                .cooldownMinutes(30)
                .tgAlertEnabled(true)
                .tgChatId("") // 未配置 chatId -> 优雅降级仅记日志
                .build());

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        FinancePayChannel ch = new FinancePayChannel();
        ch.setChannelCode("HLTH_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        ch.setChannelName("健康巡检通道");
        ch.setChannelType("FAST");
        ch.setBizScene("RECHARGE");
        ch.setGatewayCode("OFFLINE");
        ch.setCurrency("CNY");
        ch.setMinAmount(new BigDecimal("10"));
        ch.setMaxAmount(new BigDecimal("10000"));
        ch.setBonusRate(BigDecimal.ZERO);
        ch.setWeight(80);
        ch.setFailThreshold(5);
        ch.setConsecutiveFails(0);
        ch.setSortOrder(1);
        ch.setStatus(1);
        ch.setCreateTime(now);
        ch.setUpdateTime(now);
        payChannelMapper.insert(ch);

        MemberUser u = createMember("chuser");
        // 10 笔订单仅 4 笔成功 -> 40% < 60%
        for (int i = 0; i < 10; i++) {
            FinanceRechargeOrder o = new FinanceRechargeOrder();
            o.setOrderNo("RCH" + ch.getId() + "_" + i + "_" + UUID.randomUUID().toString().substring(0, 4));
            o.setUserId(u.getId());
            o.setAmount(new BigDecimal("100"));
            o.setChannelId(ch.getId());
            o.setChannelCode(ch.getChannelCode());
            o.setChannelName(ch.getChannelName());
            o.setStatus(i < 4 ? 1 : 2);
            o.setCreateTime(now.minusMinutes(10));
            rechargeOrderMapper.insert(o);
        }

        int tripped = channelHealthJob.inspectChannels(now);
        assertTrue(tripped >= 1);

        FinancePayChannel degraded = payChannelMapper.selectById(ch.getId());
        assertEquals(1, degraded.getWeight());
        assertEquals(80, degraded.getDegradedFromWeight());
        assertNotNull(degraded.getCircuitOpenUntil());
        assertEquals(0, new BigDecimal("40.00").compareTo(degraded.getSuccessRate1h()));

        // 手动重置恢复权重
        payChannelService.resetCircuit(ch.getId());
        FinancePayChannel restored = payChannelMapper.selectById(ch.getId());
        assertEquals(80, restored.getWeight());
        assertNull(restored.getDegradedFromWeight());
        assertNull(restored.getCircuitOpenUntil());
    }

    @Test
    void agentMentorUrlWhitelistAndWithdrawBlacklistShouldBeEnforced() {
        mockAdmin();
        AgentMentorConfigDTO bad = AgentMentorConfigDTO.builder()
                .enabled(true)
                .label("导师")
                .url("javascript:alert(1)")
                .build();
        assertThrows(BizException.class, () -> agentMentorConfigService.updateConfig(bad));

        AgentMentorConfigDTO noHost = AgentMentorConfigDTO.builder()
                .enabled(true)
                .label("导师")
                .url("https:///only-path")
                .build();
        assertThrows(BizException.class, () -> agentMentorConfigService.updateConfig(noHost));

        AgentMentorConfigDTO good = AgentMentorConfigDTO.builder()
                .enabled(true)
                .label("专属导师")
                .url("https://t.me/gamenext_mentor")
                .build();
        assertEquals("https://t.me/gamenext_mentor", agentMentorConfigService.updateConfig(good).getUrl());

        // WITHDRAW 黑名单拦截提现下单
        MemberUser u = createMember("wblk");
        MemberBankCard card = new MemberBankCard();
        card.setUserId(u.getId());
        card.setAccountType("BANK_CARD");
        card.setBankName("TEST_BANK");
        card.setAccountName("Tester");
        card.setCardNo("6222021001122334455");
        card.setIsDefault(1);
        card.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberBankCardMapper.insert(card);

        MemberBlacklistCreateReq bl = new MemberBlacklistCreateReq();
        bl.setUserId(u.getId());
        bl.setBlockType("WITHDRAW");
        bl.setReason("风控冻结提现");
        memberRiskService.addBlacklist(bl);

        mockH5User(u.getId(), u.getAccount());
        WithdrawCreateReq wreq = new WithdrawCreateReq();
        wreq.setBankCardId(card.getId());
        wreq.setAmount(new BigDecimal("100.00"));
        assertThrows(BizException.class, () -> withdrawService.createOrder(wreq));
    }
}
