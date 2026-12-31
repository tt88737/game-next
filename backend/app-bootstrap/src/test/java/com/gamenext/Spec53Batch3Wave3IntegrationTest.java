package com.gamenext;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.activity.dto.FirstLossBackConfigDTO;
import com.gamenext.activity.service.FirstRechargeLossBackService;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.WalletInitApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.JwtTokenProvider;
import com.gamenext.common.security.LoginUser;
import com.gamenext.common.util.TotpUtils;
import com.gamenext.finance.dto.PayChannelSaveReq;
import com.gamenext.finance.dto.RechargeCreateReq;
import com.gamenext.finance.dto.WithdrawCreateReq;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.mapper.FinancePayChannelMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import com.gamenext.finance.service.FinancePayChannelService;
import com.gamenext.finance.service.FinanceRechargeService;
import com.gamenext.finance.service.FinanceWithdrawService;
import com.gamenext.game.dto.AdminLotteryPlaySaveReq;
import com.gamenext.game.dto.LotteryBetReq;
import com.gamenext.game.dto.ThirdLaunchReq;
import com.gamenext.game.dto.ThirdSimRoundReq;
import com.gamenext.game.entity.GameLotteryPlayConfig;
import com.gamenext.game.mapper.GameLotteryPlayConfigMapper;
import com.gamenext.game.service.AdminGameConfigService;
import com.gamenext.member.dto.H5RegisterReq;
import com.gamenext.member.dto.KycAuditReq;
import com.gamenext.member.dto.KycSubmissionVO;
import com.gamenext.member.dto.KycSubmitReq;
import com.gamenext.member.dto.ResponsibleGamingUpdateReq;
import com.gamenext.member.dto.ResponsibleGamingVO;
import com.gamenext.member.entity.MemberBankCard;
import com.gamenext.member.entity.MemberKycSubmission;
import com.gamenext.member.entity.MemberResponsibleGaming;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberBankCardMapper;
import com.gamenext.member.mapper.MemberKycSubmissionMapper;
import com.gamenext.member.mapper.MemberResponsibleGamingMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import com.gamenext.member.service.MemberAuthService;
import com.gamenext.member.service.MemberComplianceService;
import com.gamenext.game.service.LotteryEngineService;
import com.gamenext.game.service.ThirdGameService;
import com.gamenext.system.dto.AdminProfileVO;
import com.gamenext.system.dto.AuditLogDiffVO;
import com.gamenext.system.dto.AuditLogRollbackReq;
import com.gamenext.system.dto.AuditLogRollbackRespVO;
import com.gamenext.system.dto.LegalConsentReq;
import com.gamenext.system.dto.LegalDocumentSaveReq;
import com.gamenext.system.dto.LegalDocumentVO;
import com.gamenext.system.dto.SiteConfigSaveReq;
import com.gamenext.system.dto.SysAuditLogPageQuery;
import com.gamenext.system.dto.SysConfigUpdateReq;
import com.gamenext.system.entity.MemberLegalConsent;
import com.gamenext.system.entity.SysAuditLog;
import com.gamenext.system.entity.SysConfig;
import com.gamenext.system.entity.SysUser;
import com.gamenext.system.mapper.MemberLegalConsentMapper;
import com.gamenext.system.mapper.SysAuditLogMapper;
import com.gamenext.system.mapper.SysConfigMapper;
import com.gamenext.system.mapper.SysUserMapper;
import com.gamenext.system.service.LegalDocumentService;
import com.gamenext.system.service.SiteConfigService;
import com.gamenext.system.service.SysAuditLogService;
import com.gamenext.system.service.SysAuthService;
import com.gamenext.system.service.SysConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec53Batch3Wave3IntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private SysConfigMapper sysConfigMapper;
    @Autowired private SysConfigService sysConfigService;
    @Autowired private SysConfigMutationApi sysConfigMutationApi;
    @Autowired private SiteConfigService siteConfigService;
    @Autowired private SysAuditLogMapper sysAuditLogMapper;
    @Autowired private SysAuditLogService sysAuditLogService;
    @Autowired private SysUserMapper sysUserMapper;
    @Autowired private SysAuthService sysAuthService;
    @Autowired private LegalDocumentService legalDocumentService;
    @Autowired private MemberLegalConsentMapper legalConsentMapper;

    @Autowired private AdminGameConfigService adminGameConfigService;
    @Autowired private GameLotteryPlayConfigMapper playConfigMapper;
    @Autowired private FinancePayChannelMapper payChannelMapper;
    @Autowired private FinancePayChannelService payChannelService;
    @Autowired private FirstRechargeLossBackService firstLossBackService;

    @Autowired private MemberAuthService memberAuthService;
    @Autowired private MemberUserMapper memberUserMapper;
    @Autowired private MemberBankCardMapper memberBankCardMapper;
    @Autowired private MemberResponsibleGamingMapper rgMapper;
    @Autowired private MemberKycSubmissionMapper kycMapper;
    @Autowired private MemberComplianceService memberComplianceService;
    @Autowired private WalletInitApi walletInitApi;
    @Autowired private FinanceWalletMapper walletMapper;
    @Autowired private FinanceRechargeService rechargeService;
    @Autowired private FinanceWithdrawService withdrawService;
    @Autowired private LotteryEngineService lotteryEngineService;
    @Autowired private ThirdGameService thirdGameService;

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        AuditSnapshotContext.clear();
        sysConfigMutationApi.upsertValue("admin_require_2fa_high_risk", "高危配置回滚强制校验管理员2FA", "0", "security", "");
        sysConfigMutationApi.upsertValue("compliance_require_age_terms", "注册强制确认年满18岁及同意协议", "0", "compliance", "");
        sysConfigMutationApi.upsertValue("compliance_require_kyc_for_withdraw", "提现强制要求KYC实名通过", "0", "compliance", "");
        sysConfigMutationApi.upsertValue("compliance_enable_responsible_gaming", "启用负责任博彩自助限额与强拦截", "1", "compliance", "");
        sysConfigMutationApi.upsertValue("site_name", "站点名称", "Game Next", "general", "平台展示名称");
    }

    private void mockSuperAdmin() {
        LoginUser admin = new LoginUser(1L, "admin", LoginUser.TYPE_ADMIN, List.of("SUPER_ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_SUPER_ADMIN")))
        );
    }

    private void mockH5User(Long userId, String account) {
        LoginUser h5 = new LoginUser(userId, account, LoginUser.TYPE_H5, List.of("MEMBER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(h5, null,
                        List.of(new SimpleGrantedAuthority("ROLE_H5"), new SimpleGrantedAuthority("ROLE_MEMBER")))
        );
    }

    private MemberUser createActiveMemberWithBalance(BigDecimal balance) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        MemberUser user = new MemberUser();
        user.setAccount("u53_" + suffix);
        user.setPasswordHash("x");
        user.setNickname("nick_" + suffix);
        user.setStatus(1);
        user.setInviteCode("I" + suffix.substring(0, 7).toUpperCase());
        user.setParentId(0L);
        user.setVipLevel(0);
        user.setVipExp(0L);
        user.setKycStatus("UNSUBMITTED");
        user.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.insert(user);
        walletInitApi.initWallet(user.getId());
        if (balance != null && balance.compareTo(BigDecimal.ZERO) > 0) {
            FinanceWallet w = walletMapper.selectById(user.getId());
            w.setBalance(balance);
            w.setRequiredTurnover(BigDecimal.ZERO);
            walletMapper.updateById(w);
        }
        return user;
    }

    private String insertSnapshotAuditLog(String targetType, String targetId, String beforeJson, String afterJson) {
        SysAuditLog log = new SysAuditLog();
        log.setOperatorId(1L);
        log.setOperatorName("admin");
        log.setModule("测试模块");
        log.setAction("测试高危配置变更");
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setRequestMethod("PUT");
        log.setRequestUri("/api/v1/admin/test");
        log.setBeforeJson(beforeJson);
        log.setAfterJson(afterJson);
        log.setClientIp("127.0.0.1");
        log.setStatus(1);
        log.setCostMs(5L);
        log.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysAuditLogMapper.insert(log);
        return String.valueOf(log.getId());
    }

    @Test
    void testFiveHighRiskConfigSnapshotDiffAndRollback() throws Exception {
        mockSuperAdmin();
        String superAdminToken = jwtTokenProvider.generateToken(
                new LoginUser(1L, "admin", LoginUser.TYPE_ADMIN, List.of("SUPER_ADMIN")));
        String normalAdminToken = jwtTokenProvider.generateToken(
                new LoginUser(99L, "ops_user", LoginUser.TYPE_ADMIN, List.of("OPS")));

        // 1. SITE_CONFIG：写入真实 s3SecretKey，验证脱敏快照回滚绝不覆盖真实密钥
        String realS3Secret = "REAL-S3-SECRET-VALUE-987654";
        sysConfigMutationApi.upsertValue("storage_s3_secret_key", "S3 Secret Key", realS3Secret, "storage", "");
        sysConfigMutationApi.upsertValue("storage_s3_access_key", "S3 Access Key", "REAL-AK-123456", "storage", "");
        String siteBefore = siteConfigService.captureSnapshot("GLOBAL");
        assertFalse(siteBefore.contains(realS3Secret), "快照必须脱敏 S3 Secret");
        assertTrue(siteBefore.contains("\"***\""), "脱敏占位符应为 ***");

        SiteConfigSaveReq siteReq = new SiteConfigSaveReq();
        SiteConfigSaveReq.BrandReq brandReq = new SiteConfigSaveReq.BrandReq();
        brandReq.setSiteName("Spec53RenamedSite");
        siteReq.setBrand(brandReq);
        siteConfigService.saveSiteConfigBundle(siteReq);
        String siteAfter = siteConfigService.captureSnapshot("GLOBAL");
        Long siteLogId = Long.valueOf(insertSnapshotAuditLog("SITE_CONFIG", "GLOBAL", siteBefore, siteAfter));

        // 非 SUPER_ADMIN 访问 diff / rollback 必须 403
        mockMvc.perform(get("/api/v1/admin/system/audit-logs/" + siteLogId + "/diff")
                        .header("Authorization", "Bearer " + normalAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/system/audit-logs/" + siteLogId + "/rollback")
                        .header("Authorization", "Bearer " + normalAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirm\":true}"))
                .andExpect(status().isForbidden());

        // SUPER_ADMIN 调用 diff 与 rollback
        AuditLogDiffVO siteDiff = sysAuditLogService.getDiff(siteLogId);
        assertTrue(Boolean.TRUE.equals(siteDiff.getCanRollback()));
        assertTrue(siteDiff.getDiffs().stream().anyMatch(d -> d.getField().equals("brand.siteName")));

        AuditLogRollbackReq rbReq = new AuditLogRollbackReq();
        rbReq.setConfirm(true);
        AuditLogRollbackRespVO siteRb = sysAuditLogService.rollback(siteLogId, rbReq);
        assertFalse(siteRb.getPreservedSecretFields().isEmpty(), "必须记录保留的脱敏密钥字段");
        SysConfig persistedS3 = sysConfigMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, "storage_s3_secret_key"));
        assertEquals(realS3Secret, persistedS3.getConfigValue(), "回滚绝不能用脱敏占位符覆盖真实密钥！");

        // 2. SYS_CONFIG
        SysConfig cfg = new SysConfig();
        cfg.setConfigKey("spec53_test_key_" + UUID.randomUUID().toString().substring(0, 6));
        cfg.setConfigName("测试参数");
        cfg.setConfigValue("OLD_VAL");
        cfg.setConfigGroup("general");
        cfg.setRemark("r");
        cfg.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysConfigMapper.insert(cfg);
        String sysBefore = sysConfigService.captureSnapshot(String.valueOf(cfg.getId()));
        SysConfigUpdateReq upd = new SysConfigUpdateReq();
        upd.setConfigName("测试参数新名");
        upd.setConfigValue("NEW_VAL");
        upd.setConfigGroup("general");
        sysConfigService.updateConfig(cfg.getId(), upd);
        String sysAfter = sysConfigService.captureSnapshot(String.valueOf(cfg.getId()));
        Long sysLogId = Long.valueOf(insertSnapshotAuditLog("SYS_CONFIG", String.valueOf(cfg.getId()), sysBefore, sysAfter));
        sysAuditLogService.rollback(sysLogId, rbReq);
        assertEquals("OLD_VAL", sysConfigMapper.selectById(cfg.getId()).getConfigValue());

        // 3. GAME_PLAY_ODDS
        GameLotteryPlayConfig play = playConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryPlayConfig>().last("LIMIT 1")).get(0);
        BigDecimal origOdds = play.getOdds();
        String playBefore = adminGameConfigService.captureSnapshot(String.valueOf(play.getId()));
        AdminLotteryPlaySaveReq playReq = new AdminLotteryPlaySaveReq();
        playReq.setPlayName(play.getPlayName());
        playReq.setOdds(origOdds.add(new BigDecimal("0.50")));
        playReq.setMinBet(play.getMinBet());
        playReq.setMaxBet(play.getMaxBet());
        playReq.setPeriodMaxBet(play.getPeriodMaxBet());
        playReq.setStatus(play.getStatus());
        playReq.setSortOrder(play.getSortOrder());
        adminGameConfigService.updateLotteryPlay(play.getId(), playReq);
        assertEquals(0, origOdds.add(new BigDecimal("0.50")).compareTo(playConfigMapper.selectById(play.getId()).getOdds()));
        String playAfter = adminGameConfigService.captureSnapshot(String.valueOf(play.getId()));
        Long playLogId = Long.valueOf(insertSnapshotAuditLog("GAME_PLAY_ODDS", String.valueOf(play.getId()), playBefore, playAfter));
        sysAuditLogService.rollback(playLogId, rbReq);
        assertEquals(0, origOdds.compareTo(playConfigMapper.selectById(play.getId()).getOdds()));

        // 4. PAY_CHANNEL：验证 gatewayConfigJson 内 secret 脱敏后回滚绝不覆盖真实密钥
        String realPaySecret = "PAY-GW-SECRET-ABC999";
        FinancePayChannel ch = new FinancePayChannel();
        ch.setChannelCode("CH53_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        ch.setChannelName("测试渠道53");
        ch.setChannelType("FAST");
        ch.setBizScene("RECHARGE");
        ch.setGatewayCode("OFFLINE");
        ch.setCurrency("CNY");
        ch.setGatewayConfigJson("{\"secret\":\"" + realPaySecret + "\",\"merchantNo\":\"M001\"}");
        ch.setMinAmount(new BigDecimal("10"));
        ch.setMaxAmount(new BigDecimal("10000"));
        ch.setBonusRate(BigDecimal.ZERO);
        ch.setFeeRate(BigDecimal.ZERO);
        ch.setFixedFee(BigDecimal.ZERO);
        ch.setDailyLimit(BigDecimal.ZERO);
        ch.setWeight(100);
        ch.setFailThreshold(5);
        ch.setConsecutiveFails(0);
        ch.setSortOrder(1);
        ch.setStatus(1);
        ch.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        ch.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        payChannelMapper.insert(ch);

        String chBefore = payChannelService.captureSnapshot(String.valueOf(ch.getId()));
        assertFalse(chBefore.contains(realPaySecret), "支付通道快照必须脱敏 secret");
        PayChannelSaveReq chReq = new PayChannelSaveReq();
        chReq.setChannelCode(ch.getChannelCode());
        chReq.setChannelName("改名后渠道");
        chReq.setChannelType("FAST");
        chReq.setBizScene("RECHARGE");
        chReq.setGatewayCode("OFFLINE");
        chReq.setCurrency("CNY");
        chReq.setGatewayConfigJson("{\"secret\":\"***\",\"merchantNo\":\"M002\"}");
        chReq.setMinAmount(new BigDecimal("10"));
        chReq.setMaxAmount(new BigDecimal("10000"));
        chReq.setBonusRate(BigDecimal.ZERO);
        chReq.setSortOrder(1);
        chReq.setStatus(1);
        payChannelService.updateChannel(ch.getId(), chReq);
        assertTrue(payChannelMapper.selectById(ch.getId()).getGatewayConfigJson().contains(realPaySecret),
                "GatewayCryptoUtils 必须识别 *** 并保留真实密钥");

        String chAfter = payChannelService.captureSnapshot(String.valueOf(ch.getId()));
        Long chLogId = Long.valueOf(insertSnapshotAuditLog("PAY_CHANNEL", String.valueOf(ch.getId()), chBefore, chAfter));
        AuditLogRollbackRespVO chRb = sysAuditLogService.rollback(chLogId, rbReq);
        assertTrue(chRb.getPreservedSecretFields().stream().anyMatch(k -> k.contains("secret")));
        FinancePayChannel restoredCh = payChannelMapper.selectById(ch.getId());
        assertEquals("测试渠道53", restoredCh.getChannelName());
        assertTrue(restoredCh.getGatewayConfigJson().contains(realPaySecret), "回滚后支付通道真实密钥必须完好无损！");

        // 5. ACTIVITY_FIRST_LOSS
        FirstLossBackConfigDTO flbBeforeCfg = firstLossBackService.getConfig();
        String flbBefore = firstLossBackService.captureSnapshot("FIRST_LOSS_BACK");
        FirstLossBackConfigDTO flbNew = FirstLossBackConfigDTO.builder()
                .enabled(true)
                .rate(new BigDecimal("0.25"))
                .maxAmount(flbBeforeCfg.getMaxAmount())
                .minRecharge(flbBeforeCfg.getMinRecharge())
                .minLoss(flbBeforeCfg.getMinLoss())
                .turnoverMultiplier(flbBeforeCfg.getTurnoverMultiplier())
                .autoPayoutEnabled(flbBeforeCfg.getAutoPayoutEnabled())
                .build();
        firstLossBackService.updateConfig(flbNew);
        String flbAfter = firstLossBackService.captureSnapshot("FIRST_LOSS_BACK");
        Long flbLogId = Long.valueOf(insertSnapshotAuditLog("ACTIVITY_FIRST_LOSS", "FIRST_LOSS_BACK", flbBefore, flbAfter));
        // 通过 MockMvc 验证 SUPER_ADMIN 回滚写入带 rollback_of_id 的新审计记录，并返回 newAuditLogId
        String rbBody = mockMvc.perform(post("/api/v1/admin/system/audit-logs/" + flbLogId + "/rollback")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirm\":true,\"reason\":\"回归还原\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.newAuditLogId").isNumber())
                .andReturn().getResponse().getContentAsString();
        Long newAuditLogId = objectMapper.readTree(rbBody).path("data").path("newAuditLogId").asLong();
        assertNotNull(newAuditLogId);
        SysAuditLog createdRbLog = sysAuditLogMapper.selectById(newAuditLogId);
        assertNotNull(createdRbLog);
        assertEquals(flbLogId, createdRbLog.getRollbackOfId());
        assertEquals(0, flbBeforeCfg.getRate().compareTo(firstLossBackService.getConfig().getRate()));

        // 筛选参数校验
        SysAuditLogPageQuery pq = new SysAuditLogPageQuery();
        pq.setTargetType("ACTIVITY_FIRST_LOSS");
        pq.setHasSnapshot(true);
        assertFalse(sysAuditLogService.pageAuditLogs(pq).getRecords().isEmpty());

        // 开启 admin_require_2fa_high_risk 时，未启 2FA 的超管执行回滚必须拦截 40300
        mockSuperAdmin();
        sysConfigMutationApi.upsertValue("admin_require_2fa_high_risk", "高危配置回滚强制校验管理员2FA", "1", "security", "");
        SysUser adminUser = sysUserMapper.selectById(1L);
        Integer origTotpEnabled = adminUser.getTotpEnabled();
        String origTotpSecret = adminUser.getTotpSecret();
        try {
            adminUser.setTotpEnabled(0);
            adminUser.setTotpSecret(null);
            sysUserMapper.updateById(adminUser);

            BizException ex = assertThrows(BizException.class, () -> sysAuditLogService.rollback(flbLogId, rbReq));
            assertEquals(ErrorCode.FORBIDDEN.getCode(), ex.getCode());

            // AdminProfileVO highRiskRoleWithout2fa 验证
            AdminProfileVO profile = sysAuthService.getCurrentProfile();
            assertTrue(profile.getRoleCodes().contains("SUPER_ADMIN"));
            assertTrue(Boolean.TRUE.equals(profile.getRequire2faHighRisk()));
            assertTrue(Boolean.TRUE.equals(profile.getHighRiskRoleWithout2fa()));

            // 绑定并启用 2FA 后，凭正确动态码可正常回滚
            String secret = TotpUtils.generateSecret();
            adminUser.setTotpSecret(secret);
            adminUser.setTotpEnabled(1);
            sysUserMapper.updateById(adminUser);
            rbReq.setTotpCode(TotpUtils.generateCurrentCode(secret));
            assertDoesNotThrow(() -> sysAuditLogService.rollback(flbLogId, rbReq));
        } finally {
            adminUser.setTotpEnabled(origTotpEnabled);
            adminUser.setTotpSecret(origTotpSecret);
            sysUserMapper.updateById(adminUser);
        }
    }

    @Test
    void testAgeTermsConsentAndReconsentFlow() {
        sysConfigMutationApi.upsertValue("compliance_require_age_terms", "注册强制确认年满18岁及同意协议", "1", "compliance", "");
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);

        H5RegisterReq reqNoTerms = new H5RegisterReq();
        reqNoTerms.setAccount("age_" + suffix);
        reqNoTerms.setPassword("Pass123456");
        BizException ex = assertThrows(BizException.class, () -> memberAuthService.register(reqNoTerms, "127.0.0.1"));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), ex.getCode());

        H5RegisterReq reqOk = new H5RegisterReq();
        reqOk.setAccount("age_" + suffix);
        reqOk.setPassword("Pass123456");
        reqOk.setAcceptTerms(true);
        reqOk.setLocale("zh-CN");
        var authResp = memberAuthService.register(reqOk, "127.0.0.1");

        Long consentCount = legalConsentMapper.selectCount(
                new LambdaQueryWrapper<MemberLegalConsent>().eq(MemberLegalConsent::getUserId, authResp.getUserId()));
        assertTrue(consentCount != null && consentCount >= 2, "注册必须幂等记录 TERMS 与 PRIVACY 同意留痕");

        // 语种回退验证（不存在语种回退 en-US -> zh-CN）
        List<LegalDocumentVO> docs = legalDocumentService.listPublicDocuments("TERMS", "fr-FR");
        assertEquals(1, docs.size());
        assertEquals("en-US", docs.get(0).getLocale());

        // 发布 TERMS 2.0.0 并要求重签
        LegalDocumentSaveReq saveReq = new LegalDocumentSaveReq();
        saveReq.setDocType("TERMS");
        saveReq.setLocale("zh-CN");
        saveReq.setVersion("2.0.0");
        saveReq.setTitle("服务条款 v2");
        saveReq.setContentMd("# 服务条款 v2");
        saveReq.setRequireReconsent(true);
        saveReq.setPublished(true);
        legalDocumentService.saveDocument(saveReq);

        mockH5User(authResp.getUserId(), authResp.getAccount());
        List<LegalDocumentVO> pending = legalDocumentService.listPendingReconsent("zh-CN");
        assertTrue(pending.stream().anyMatch(d -> "TERMS".equals(d.getDocType()) && "2.0.0".equals(d.getVersion())));

        LegalConsentReq consentReq = new LegalConsentReq();
        consentReq.setDocType("TERMS");
        consentReq.setVersion("2.0.0");
        legalDocumentService.submitConsent(consentReq, "127.0.0.1");
        // 幂等重复提交不报错
        legalDocumentService.submitConsent(consentReq, "127.0.0.1");

        List<LegalDocumentVO> afterPending = legalDocumentService.listPendingReconsent("zh-CN");
        assertFalse(afterPending.stream().anyMatch(d -> "TERMS".equals(d.getDocType()) && "2.0.0".equals(d.getVersion())));

        // 还原版本以免影响其他测试
        saveReq.setVersion("1.0.0");
        saveReq.setRequireReconsent(false);
        legalDocumentService.saveDocument(saveReq);
    }

    @Test
    void testResponsibleGamingLimitsAndEnforcement() {
        MemberUser user = createActiveMemberWithBalance(new BigDecimal("1000.00"));
        mockH5User(user.getId(), user.getAccount());

        // 1. 层级校验：daily > weekly 拦截
        ResponsibleGamingUpdateReq bad = new ResponsibleGamingUpdateReq();
        bad.setDailyDepositLimit(new BigDecimal("500"));
        bad.setWeeklyDepositLimit(new BigDecimal("300"));
        BizException hierarchyEx = assertThrows(BizException.class,
                () -> memberComplianceService.updateMyResponsibleGaming(bad));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), hierarchyEx.getCode());

        // 2. 首次设置立即生效
        ResponsibleGamingUpdateReq init = new ResponsibleGamingUpdateReq();
        init.setDailyDepositLimit(new BigDecimal("200"));
        init.setWeeklyDepositLimit(new BigDecimal("1000"));
        init.setMonthlyDepositLimit(new BigDecimal("3000"));
        ResponsibleGamingVO vo1 = memberComplianceService.updateMyResponsibleGaming(init);
        assertEquals(0, new BigDecimal("200").compareTo(vo1.getDailyDepositLimit()));

        // 3. 收紧立即生效
        ResponsibleGamingUpdateReq tighten = new ResponsibleGamingUpdateReq();
        tighten.setDailyDepositLimit(new BigDecimal("100"));
        ResponsibleGamingVO vo2 = memberComplianceService.updateMyResponsibleGaming(tighten);
        assertEquals(0, new BigDecimal("100").compareTo(vo2.getDailyDepositLimit()));

        // 4. 放宽延迟 24h（进入 pendingLimits）
        ResponsibleGamingUpdateReq loosen = new ResponsibleGamingUpdateReq();
        loosen.setDailyDepositLimit(new BigDecimal("500"));
        ResponsibleGamingVO vo3 = memberComplianceService.updateMyResponsibleGaming(loosen);
        assertEquals(0, new BigDecimal("100").compareTo(vo3.getDailyDepositLimit()), "放宽不可立即生效");
        assertTrue(vo3.getPendingLimits().containsKey("dailyDepositLimit"));

        // 超每日充值限额强拦截（40001）
        RechargeCreateReq rcgOver = new RechargeCreateReq();
        rcgOver.setChannelName("BANK_TEST");
        rcgOver.setAmount(new BigDecimal("150"));
        BizException depEx = assertThrows(BizException.class, () -> rechargeService.createOrder(rcgOver));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), depEx.getCode());

        // 模拟 24h 到期触发惰性晋升
        MemberResponsibleGaming row = rgMapper.selectById(user.getId());
        String expiredTime = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String expiredPending = row.getPendingLimitsJson().replaceAll(
                "\"effectiveAt\":\"[^\"]+\"",
                "\"effectiveAt\":\"" + expiredTime + "\""
        );
        row.setPendingLimitsJson(expiredPending);
        rgMapper.updateById(row);
        ResponsibleGamingVO promoted = memberComplianceService.getMyResponsibleGaming();
        assertEquals(0, new BigDecimal("500").compareTo(promoted.getDailyDepositLimit()));
        assertTrue(promoted.getPendingLimits().isEmpty());

        // 5. 开启 72h 冷静期后不可缩短为 24h，且强拦截充值/彩票下注/三方真钱启动与模拟局
        ResponsibleGamingUpdateReq cool72 = new ResponsibleGamingUpdateReq();
        cool72.setCoolingOffHours(72);
        memberComplianceService.updateMyResponsibleGaming(cool72);

        ResponsibleGamingUpdateReq cool24 = new ResponsibleGamingUpdateReq();
        cool24.setCoolingOffHours(24);
        assertThrows(BizException.class, () -> memberComplianceService.updateMyResponsibleGaming(cool24));

        RechargeCreateReq rcgCool = new RechargeCreateReq();
        rcgCool.setChannelName("BANK_TEST");
        rcgCool.setAmount(new BigDecimal("50"));
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> rechargeService.createOrder(rcgCool)).getCode());

        LotteryBetReq betReq = new LotteryBetReq();
        betReq.setRoomCode("LUCKY3_60S");
        betReq.setIssueNo("202612310001");
        betReq.setPlayCode("BIG_SMALL");
        betReq.setBetContent("BIG");
        betReq.setBetAmount(new BigDecimal("10"));
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> lotteryEngineService.placeBet(betReq)).getCode());

        ThirdLaunchReq launchReal = new ThirdLaunchReq();
        launchReal.setGameCode("SLOTS_FORTUNE_TIGER");
        launchReal.setMode("REAL");
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> thirdGameService.launchThirdGame(launchReal)).getCode());

        ThirdSimRoundReq simReq = new ThirdSimRoundReq();
        simReq.setGameCode("SLOTS_FORTUNE_TIGER");
        simReq.setRoundOrderNo("RND53_" + UUID.randomUUID().toString().substring(0, 8));
        simReq.setBetAmount(new BigDecimal("10"));
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> thirdGameService.playSimRound(simReq)).getCode());
    }

    @Test
    void testKycSubmitAuditCasAndWithdrawBlock() throws Exception {
        sysConfigMutationApi.upsertValue("compliance_require_kyc_for_withdraw", "提现强制要求KYC实名通过", "1", "compliance", "");

        MemberUser u1 = createActiveMemberWithBalance(new BigDecimal("1000.00"));
        MemberUser u2 = createActiveMemberWithBalance(new BigDecimal("1000.00"));
        MemberBankCard card1 = new MemberBankCard();
        card1.setUserId(u1.getId());
        card1.setAccountType("BANK_CARD");
        card1.setBankName("TEST");
        card1.setCardNo("6222000011112222");
        card1.setAccountName("Tester");
        card1.setIsDefault(1);
        card1.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberBankCardMapper.insert(card1);

        // 1. 未通过 KYC 提现被强拦截 40001
        mockH5User(u1.getId(), u1.getAccount());
        WithdrawCreateReq wdReq = new WithdrawCreateReq();
        wdReq.setBankCardId(card1.getId());
        wdReq.setAmount(new BigDecimal("100"));
        BizException wdBlockEx = assertThrows(BizException.class, () -> withdrawService.createOrder(wdReq));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), wdBlockEx.getCode());

        // 2. 非法外链与路径穿越拒绝 40001
        KycSubmitReq badUrl = new KycSubmitReq();
        badUrl.setRealName("Alice");
        badUrl.setIdType("PASSPORT");
        badUrl.setIdNumber("P123456789");
        badUrl.setFrontImageUrl("https://evil.example.com/fake.png");
        assertEquals(ErrorCode.PARAM_ERROR.getCode(),
                assertThrows(BizException.class, () -> memberComplianceService.submitKyc(badUrl)).getCode());

        badUrl.setFrontImageUrl("/uploads/../etc/passwd");
        assertEquals(ErrorCode.PARAM_ERROR.getCode(),
                assertThrows(BizException.class, () -> memberComplianceService.submitKyc(badUrl)).getCode());

        // 3. 合法提交：零明文落库、仅返回掩码
        String plainId = "P987654321" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        KycSubmitReq valid = new KycSubmitReq();
        valid.setRealName("Alice Smith");
        valid.setIdType("PASSPORT");
        valid.setIdNumber(plainId);
        valid.setFrontImageUrl("/uploads/kyc/front.png");
        KycSubmissionVO submitted = memberComplianceService.submitKyc(valid);
        assertEquals("PENDING", submitted.getStatus());
        assertFalse(submitted.getIdNumberMasked().contains(plainId));

        MemberKycSubmission rawRow = kycMapper.selectById(submitted.getId());
        assertNotEquals(plainId, rawRow.getIdNumberMasked());
        assertEquals(64, rawRow.getIdNumberHash().length());
        assertFalse(objectMapper.valueToTree(rawRow).toString().contains(plainId), "数据库实体严禁保存明文证件号");

        // 4. u2 使用相同证件号提交 -> 40900 查重
        mockH5User(u2.getId(), u2.getAccount());
        KycSubmitReq dup = new KycSubmitReq();
        dup.setRealName("Bob");
        dup.setIdType("PASSPORT");
        dup.setIdNumber(plainId);
        dup.setFrontImageUrl("/uploads/kyc/front2.png");
        assertEquals(ErrorCode.DUPLICATE_DATA.getCode(),
                assertThrows(BizException.class, () -> memberComplianceService.submitKyc(dup)).getCode());

        // 5. 管理员审核 APPROVED + 重复审核 CAS 拦截
        mockSuperAdmin();
        KycAuditReq approve = new KycAuditReq();
        approve.setDecision("APPROVED");
        memberComplianceService.auditKyc(submitted.getId(), approve);
        assertEquals("APPROVED", memberUserMapper.selectById(u1.getId()).getKycStatus());

        BizException casEx = assertThrows(BizException.class,
                () -> memberComplianceService.auditKyc(submitted.getId(), approve));
        assertEquals(ErrorCode.ORDER_ALREADY_HANDLED.getCode(), casEx.getCode());

        // 6. 审核通过后 u1 提现正常放行
        mockH5User(u1.getId(), u1.getAccount());
        var wdOk = withdrawService.createOrder(wdReq);
        assertNotNull(wdOk.getOrderNo());

        // 7. M-1: 匿名访问 /uploads/kyc/** 必须拒绝；鉴权读图校验归属权与安全响应头
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
        MockMultipartFile pngFile = new MockMultipartFile("file", "id.png", "image/png", pngBytes);
        String uploadedUrl = memberComplianceService.uploadKycImage(pngFile).get("url");
        assertTrue(uploadedUrl.startsWith("/uploads/kyc/" + u1.getId() + "_"));

        int anonStatus = mockMvc.perform(get(uploadedUrl)).andReturn().getResponse().getStatus();
        assertTrue(anonStatus == 401 || anonStatus == 403, "匿名访问 KYC 目录必须被拒绝，实际=" + anonStatus);

        String u1Token = jwtTokenProvider.generateToken(
                new LoginUser(u1.getId(), u1.getAccount(), LoginUser.TYPE_H5, List.of("MEMBER")));
        String u2Token = jwtTokenProvider.generateToken(
                new LoginUser(u2.getId(), u2.getAccount(), LoginUser.TYPE_H5, List.of("MEMBER")));
        String adminToken = jwtTokenProvider.generateToken(
                new LoginUser(1L, "admin", LoginUser.TYPE_ADMIN, List.of("SUPER_ADMIN")));

        mockMvc.perform(get("/api/v1/h5/member/kyc/file")
                        .param("path", uploadedUrl)
                        .header("Authorization", "Bearer " + u1Token))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));

        mockMvc.perform(get("/api/v1/h5/member/kyc/file")
                        .param("path", uploadedUrl)
                        .header("Authorization", "Bearer " + u2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/member/kyc/file")
                        .param("path", uploadedUrl)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 8. M-3: pageAdminKyc 支持 userId 精确筛选与 realName 模糊检索
        var byUserId = memberComplianceService.pageAdminKyc(null, u1.getId(), null, 1, 10);
        assertEquals(1, byUserId.getTotal());
        assertEquals(u1.getId(), byUserId.getRecords().get(0).getUserId());

        var byRealName = memberComplianceService.pageAdminKyc(null, null, "Alice Sm", 1, 10);
        assertTrue(byRealName.getRecords().stream().anyMatch(r -> r.getId().equals(submitted.getId())));
    }

    @Test
    void testDailyNetLossOnlyCountsSettledLotteryAndThirdRound() {
        MemberUser u = createActiveMemberWithBalance(new BigDecimal("1000.00"));
        mockH5User(u.getId(), u.getAccount());
        ResponsibleGamingUpdateReq req = new ResponsibleGamingUpdateReq();
        req.setDailyLossLimit(new BigDecimal("100.00"));
        memberComplianceService.updateMyResponsibleGaming(req);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        // 未开奖彩票单 (status=0) 与已取消三方局 (status=2) 不计入亏损
        jdbcTemplate.update(
                "INSERT INTO game_lottery_bet (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content, bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time) "
                        + "VALUES (?, ?, 'LUCKY3', 'LUCKY3_60S', 'I1', 'BIG_SMALL', 'BIG', 80.00, 0, 80.00, 1.95, 0, 0, ?)",
                "B53_P_" + UUID.randomUUID().toString().substring(0, 8), u.getId(), now
        );
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, create_time, settle_time) "
                        + "VALUES (?, ?, 'G1', 'P1', 90.00, 0, 'CANCEL', 2, ?, ?)",
                "R53_C_" + UUID.randomUUID().toString().substring(0, 8), u.getId(), now, now
        );
        assertDoesNotThrow(() -> memberComplianceService.checkBetAllowed(u.getId()),
                "未结算彩票单与已取消三方局不得触发当日亏损限额");

        // 写入已结算亏损：彩票 60 (status=2) + 三方 50 (status=1) = 110 >= 100 -> 强拦截 40001
        jdbcTemplate.update(
                "INSERT INTO game_lottery_bet (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content, bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time, settle_time) "
                        + "VALUES (?, ?, 'LUCKY3', 'LUCKY3_60S', 'I2', 'BIG_SMALL', 'BIG', 60.00, 0, 60.00, 1.95, 0, 2, ?, ?)",
                "B53_L_" + UUID.randomUUID().toString().substring(0, 8), u.getId(), now, now
        );
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, create_time, settle_time) "
                        + "VALUES (?, ?, 'G1', 'P1', 50.00, 0, 'LOSE', 1, ?, ?)",
                "R53_L_" + UUID.randomUUID().toString().substring(0, 8), u.getId(), now, now
        );
        BizException ex = assertThrows(BizException.class, () -> memberComplianceService.checkBetAllowed(u.getId()));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), ex.getCode());
    }
}
