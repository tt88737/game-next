package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.BankCardSnapshotDTO;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.api.WalletSnapshotDTO;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.AdminBankCardVO;
import com.gamenext.member.dto.AdminSubordinateVO;
import com.gamenext.member.dto.BindContactReq;
import com.gamenext.member.dto.ChangePasswordReq;
import com.gamenext.member.dto.MemberBatchActionReq;
import com.gamenext.member.dto.MemberBlacklistCreateReq;
import com.gamenext.member.dto.MemberPageQuery;
import com.gamenext.member.dto.MemberProfileVO;
import com.gamenext.member.dto.TotpCodeReq;
import com.gamenext.member.dto.TotpSetupVO;
import com.gamenext.member.dto.UpdateAvatarReq;
import com.gamenext.member.entity.MemberAgentRelation;
import com.gamenext.member.entity.MemberBankCard;
import com.gamenext.member.entity.MemberGroup;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberAgentRelationMapper;
import com.gamenext.member.mapper.MemberBankCardMapper;
import com.gamenext.member.mapper.MemberGroupMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MemberService implements MemberQueryApi {

    private final MemberUserMapper memberUserMapper;
    private final MemberBankCardMapper memberBankCardMapper;
    private final MemberAgentRelationMapper memberAgentRelationMapper;
    private final MemberGroupMapper memberGroupMapper;
    private final MemberRiskService memberRiskService;
    private final MemberComplianceService memberComplianceService;
    private final WalletQueryApi walletQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final PlatformTransactionManager transactionManager;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;

    public MemberProfileVO getCurrentProfile() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        return toProfileVO(user);
    }

    public PageResult<MemberProfileVO> pageMembers(MemberPageQuery query) {
        LambdaQueryWrapper<MemberUser> wrapper = new LambdaQueryWrapper<MemberUser>()
                .eq(query.getUserId() != null, MemberUser::getId, query.getUserId())
                .like(StringUtils.hasText(query.getAccount()), MemberUser::getAccount,
                        query.getAccount() == null ? null : query.getAccount().trim())
                .eq(query.getStatus() != null, MemberUser::getStatus, query.getStatus())
                .eq(query.getIsTest() != null, MemberUser::getIsTest, query.getIsTest())
                .eq(query.getGroupId() != null, MemberUser::getGroupId, query.getGroupId())
                .orderByDesc(MemberUser::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            Long kwUserId = parsePositiveLong(kw);
            if (kwUserId != null) {
                wrapper.and(w -> w.eq(MemberUser::getId, kwUserId).or().like(MemberUser::getAccount, kw));
            } else {
                wrapper.like(MemberUser::getAccount, kw);
            }
        }

        Page<MemberUser> page = memberUserMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<MemberUser> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> userIds = records.stream().map(MemberUser::getId).toList();
        Map<Long, WalletSnapshotDTO> walletMap = walletQueryApi.batchGetWallets(userIds);
        List<Long> groupIds = records.stream()
                .map(u -> u.getGroupId() != null ? u.getGroupId() : 1L)
                .distinct()
                .toList();
        Map<Long, String> groupNameMap = groupIds.isEmpty() ? Collections.emptyMap() :
                memberGroupMapper.selectBatchIds(groupIds).stream()
                        .collect(Collectors.toMap(MemberGroup::getId, MemberGroup::getGroupName));

        List<MemberProfileVO> vos = records.stream().map(u -> {
            MemberProfileVO vo = toProfileVO(u);
            Long gid = u.getGroupId() != null ? u.getGroupId() : 1L;
            vo.setGroupId(gid);
            vo.setGroupName(groupNameMap.getOrDefault(gid, "普通会员"));
            WalletSnapshotDTO w = walletMap.get(u.getId());
            if (w != null) {
                vo.setBalance(w.getBalance());
                vo.setFrozenBalance(w.getFrozenBalance());
                vo.setRequiredTurnover(w.getRequiredTurnover());
            }
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public MemberBriefDTO getRequiredActiveMember(Long userId) {
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "会员状态异常");
        }
        return new MemberBriefDTO(user.getId(), user.getAccount(), user.getNickname(), user.getStatus());
    }

    @Override
    public Map<Long, MemberBriefDTO> batchGetMembers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> distinctIds = userIds.stream().distinct().toList();
        return memberUserMapper.selectBatchIds(distinctIds).stream()
                .collect(Collectors.toMap(
                        MemberUser::getId,
                        u -> new MemberBriefDTO(u.getId(), u.getAccount(), u.getNickname(), u.getStatus())
                ));
    }

    @Override
    public BankCardSnapshotDTO getOwnedBankCard(Long userId, Long bankCardId) {
        MemberBankCard card = memberBankCardMapper.selectById(bankCardId);
        if (card == null || !card.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "银行卡不存在或无权使用");
        }
        return new BankCardSnapshotDTO(
                card.getId(),
                card.getUserId(),
                card.getBankName(),
                card.getAccountName(),
                card.getCardNo(),
                card.getIfscCode(),
                StringUtils.hasText(card.getAccountType()) ? card.getAccountType() : "BANK",
                card.getNetwork() == null ? "" : card.getNetwork(),
                card.getPixKeyType() == null ? "" : card.getPixKeyType(),
                card.getTaxId() == null ? "" : card.getTaxId(),
                card.getWalletAccount() == null ? "" : card.getWalletAccount()
        );
    }

    @Override
    public List<Long> findUserIdsByAccountLike(String accountLike) {
        if (!StringUtils.hasText(accountLike)) {
            return Collections.emptyList();
        }
        return memberUserMapper.selectList(
                new LambdaQueryWrapper<MemberUser>()
                        .select(MemberUser::getId)
                        .like(MemberUser::getAccount, accountLike.trim())
        ).stream().map(MemberUser::getId).toList();
    }

    @Override
    public MemberBriefDTO findByAccount(String account) {
        if (!StringUtils.hasText(account)) {
            return null;
        }
        MemberUser user = memberUserMapper.selectOne(
                new LambdaQueryWrapper<MemberUser>()
                        .eq(MemberUser::getAccount, account.trim())
                        .last("LIMIT 1")
        );
        if (user == null) {
            return null;
        }
        return new MemberBriefDTO(user.getId(), user.getAccount(), user.getNickname(), user.getStatus());
    }

    @Override
    public long countDirectSubordinates(Long userId) {
        if (userId == null) {
            return 0L;
        }
        Long cnt = memberUserMapper.selectCount(
                new LambdaQueryWrapper<MemberUser>()
                        .eq(MemberUser::getParentId, userId)
                        .eq(MemberUser::getStatus, 1)
        );
        return cnt == null ? 0L : cnt;
    }

    @Override
    public boolean hasBankCard(Long userId) {
        if (userId == null) {
            return false;
        }
        Long cnt = memberBankCardMapper.selectCount(
                new LambdaQueryWrapper<MemberBankCard>()
                        .eq(MemberBankCard::getUserId, userId)
        );
        return cnt != null && cnt > 0;
    }

    @Override
    public LocalDateTime getMemberCreateTime(Long userId) {
        if (userId == null) {
            return null;
        }
        MemberUser user = memberUserMapper.selectById(userId);
        return user != null ? user.getCreateTime() : null;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateTestFlag(Long id, Integer isTest) {
        if (isTest == null || (isTest != 0 && isTest != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "测试标记仅支持 0(正式) 或 1(测试)");
        }
        MemberUser user = memberUserMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        user.setIsTest(isTest);
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateMemberStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会员状态仅支持 0(禁用) 或 1(正常)");
        }
        MemberUser user = memberUserMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        user.setStatus(status);
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    public BatchActionResultVO batchMemberAction(MemberBatchActionReq req) {
        if (req.getIds() == null || req.getIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要操作的会员");
        }
        if (req.getIds().size() > 100) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单次批量操作最多支持 100 条");
        }
        String action = req.getAction().trim().toUpperCase(Locale.ROOT);
        if (!"FREEZE".equals(action) && !"UNFREEZE".equals(action) && !"BLACKLIST".equals(action)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "操作类型仅支持 FREEZE / UNFREEZE / BLACKLIST");
        }
        String remark = StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : "后台批量操作";

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        List<BatchActionResultVO.ItemResult> results = new ArrayList<>();
        for (Long id : req.getIds()) {
            try {
                txTemplate.executeWithoutResult(status -> {
                    switch (action) {
                        case "FREEZE" -> updateMemberStatus(id, 0);
                        case "UNFREEZE" -> updateMemberStatus(id, 1);
                        case "BLACKLIST" -> {
                            MemberBlacklistCreateReq bl = new MemberBlacklistCreateReq();
                            bl.setUserId(id);
                            bl.setBlockType("BETTING");
                            bl.setReason(remark);
                            memberRiskService.addBlacklist(bl);
                            MemberBlacklistCreateReq actBl = new MemberBlacklistCreateReq();
                            actBl.setUserId(id);
                            actBl.setBlockType("ACTIVITY");
                            actBl.setReason(remark);
                            memberRiskService.addBlacklist(actBl);
                        }
                        default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的操作: " + action);
                    }
                });
                results.add(BatchActionResultVO.ItemResult.ok(id, "处理成功"));
            } catch (Exception ex) {
                results.add(BatchActionResultVO.ItemResult.fail(id, ex.getMessage()));
            }
        }
        return BatchActionResultVO.of(results);
    }

    public void exportMembersCsv(MemberPageQuery query, HttpServletResponse response) throws IOException {
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));
        List<String> headers = List.of("会员ID", "账号", "昵称", "状态", "测试号", "分组ID", "VIP等级", "手机号(脱敏)", "邮箱(脱敏)", "注册时间");
        CsvExportHelper.writeBatchedCsv(
                response,
                "members.csv",
                headers,
                pageNo -> {
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    LambdaQueryWrapper<MemberUser> wrapper = new LambdaQueryWrapper<MemberUser>()
                            .eq(query.getUserId() != null, MemberUser::getId, query.getUserId())
                            .like(StringUtils.hasText(query.getAccount()), MemberUser::getAccount,
                                    query.getAccount() == null ? null : query.getAccount().trim())
                            .eq(query.getStatus() != null, MemberUser::getStatus, query.getStatus())
                            .eq(query.getIsTest() != null, MemberUser::getIsTest, query.getIsTest())
                            .eq(query.getGroupId() != null, MemberUser::getGroupId, query.getGroupId())
                            .orderByDesc(MemberUser::getId);
                    if (StringUtils.hasText(query.getKeyword())) {
                        String kw = query.getKeyword().trim();
                        Long kwUserId = parsePositiveLong(kw);
                        if (kwUserId != null) {
                            wrapper.and(w -> w.eq(MemberUser::getId, kwUserId).or().like(MemberUser::getAccount, kw));
                        } else {
                            wrapper.like(MemberUser::getAccount, kw);
                        }
                    }
                    wrapper.last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset);
                    return memberUserMapper.selectList(wrapper);
                },
                u -> List.of(
                        u.getId(),
                        u.getAccount(),
                        u.getNickname(),
                        Integer.valueOf(1).equals(u.getStatus()) ? "正常" : "冻结",
                        Integer.valueOf(1).equals(u.getIsTest()) ? "是" : "否",
                        u.getGroupId() == null ? 1L : u.getGroupId(),
                        u.getVipLevel() == null ? 0 : u.getVipLevel(),
                        CsvExportHelper.maskPhone(u.getPhone()),
                        CsvExportHelper.maskEmail(u.getEmail()),
                        CsvExportHelper.formatTime(u.getCreateTime(), siteZone)
                )
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void resetMemberPassword(Long id, String newPassword) {
        MemberUser user = memberUserMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword.trim()));
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void changePassword(ChangePasswordReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        if (!passwordEncoder.matches(req.getOldPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "原登录密码不正确");
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void bindContact(BindContactReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        boolean hasPhone = StringUtils.hasText(req.getPhone());
        boolean hasEmail = StringUtils.hasText(req.getEmail());
        if (!hasPhone && !hasEmail) {
            throw new BizException(ErrorCode.PARAM_ERROR, "手机号或邮箱不能同时为空");
        }
        if (hasPhone) {
            String phone = req.getPhone().trim();
            if (!phone.matches("^[+]?[0-9\\-]{6,20}$")) {
                throw new BizException(ErrorCode.PARAM_ERROR, "手机号格式不正确");
            }
            Long phoneUsed = memberUserMapper.selectCount(
                    new LambdaQueryWrapper<MemberUser>()
                            .eq(MemberUser::getPhone, phone)
                            .ne(MemberUser::getId, userId)
            );
            if (phoneUsed != null && phoneUsed > 0) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "该手机号已被其他账号绑定");
            }
            String phoneOtp = StringUtils.hasText(req.getPhoneOtpCode())
                    ? req.getPhoneOtpCode()
                    : (!hasEmail ? req.getOtpCode() : null);
            if (StringUtils.hasText(phoneOtp)) {
                otpService.verifyAndConsume(OtpService.SCENE_BIND_CONTACT, phone, phoneOtp.trim());
            } else if (otpService.isOtpEnforced()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请填写手机验证码");
            }
            user.setPhone(phone);
        }
        if (hasEmail) {
            String email = req.getEmail().trim();
            if (email.length() > 120 || !email.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) {
                throw new BizException(ErrorCode.PARAM_ERROR, "邮箱格式不正确");
            }
            Long emailUsed = memberUserMapper.selectCount(
                    new LambdaQueryWrapper<MemberUser>()
                            .eq(MemberUser::getEmail, email)
                            .ne(MemberUser::getId, userId)
            );
            if (emailUsed != null && emailUsed > 0) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "该邮箱已被其他账号绑定");
            }
            String emailOtp = StringUtils.hasText(req.getEmailOtpCode())
                    ? req.getEmailOtpCode()
                    : (!hasPhone ? req.getOtpCode() : null);
            if (StringUtils.hasText(emailOtp)) {
                otpService.verifyAndConsume(OtpService.SCENE_BIND_CONTACT, email, emailOtp.trim());
            } else if (otpService.isOtpEnforced()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请填写邮箱验证码");
            }
            user.setEmail(email);
        }
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateAvatar(UpdateAvatarReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        user.setAvatar(req.getAvatar().trim());
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public TotpSetupVO setupTotp() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        if (user.getTotpEnabled() != null && user.getTotpEnabled() == 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "您已启用 Google 2FA，请先关闭后再重新绑定");
        }
        String secret = TotpUtils.generateSecret();
        user.setTotpSecret(secret);
        user.setTotpEnabled(0);
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
        return new TotpSetupVO(secret, TotpUtils.buildOtpAuthUrl("GameNext", user.getAccount(), secret));
    }

    @Transactional(rollbackFor = Exception.class)
    public void enableTotp(TotpCodeReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        if (!StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先生成 Google 2FA 绑定密钥");
        }
        if (!TotpUtils.verifyCode(user.getTotpSecret(), req.getCode())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "6位动态验证码错误或已过期");
        }
        user.setTotpEnabled(1);
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void disableTotp(TotpCodeReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = requireMember(userId);
        if (user.getTotpEnabled() == null || user.getTotpEnabled() != 1 || !StringUtils.hasText(user.getTotpSecret())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前未启用 Google 2FA");
        }
        if (!TotpUtils.verifyCode(user.getTotpSecret(), req.getCode())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "6位动态验证码错误或已过期");
        }
        memberUserMapper.update(
                null,
                new LambdaUpdateWrapper<MemberUser>()
                        .eq(MemberUser::getId, userId)
                        .set(MemberUser::getTotpSecret, null)
                        .set(MemberUser::getTotpEnabled, 0)
                        .set(MemberUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC))
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void resetTotp(Long id) {
        requireMember(id);
        memberUserMapper.update(
                null,
                new LambdaUpdateWrapper<MemberUser>()
                        .eq(MemberUser::getId, id)
                        .set(MemberUser::getTotpSecret, null)
                        .set(MemberUser::getTotpEnabled, 0)
                        .set(MemberUser::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC))
        );
    }

    @Override
    public boolean isBlacklisted(Long userId, String blockType) {
        return memberRiskService.isBlacklisted(userId, blockType);
    }

    @Override
    public void checkDepositAllowed(Long userId, java.math.BigDecimal amount) {
        memberComplianceService.checkDepositAllowed(userId, amount);
    }

    @Override
    public void checkBetAllowed(Long userId) {
        memberComplianceService.checkBetAllowed(userId);
    }

    @Override
    public void checkWithdrawKycAllowed(Long userId) {
        memberComplianceService.checkWithdrawKycAllowed(userId);
    }

    public List<AdminBankCardVO> listAdminBankCards(Long userId) {
        requireMember(userId);
        return memberBankCardMapper.selectList(
                new LambdaQueryWrapper<MemberBankCard>()
                        .eq(MemberBankCard::getUserId, userId)
                        .orderByDesc(MemberBankCard::getIsDefault)
                        .orderByDesc(MemberBankCard::getId)
        ).stream().map(c -> new AdminBankCardVO(
                c.getId(),
                StringUtils.hasText(c.getAccountType()) ? c.getAccountType() : "BANK",
                c.getBankName(),
                c.getCardNo(),
                c.getAccountName(),
                c.getNetwork() == null ? "" : c.getNetwork(),
                c.getIsDefault() != null ? c.getIsDefault() : 0,
                1
        )).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void unbindAdminBankCard(Long userId, Long cardId) {
        requireMember(userId);
        MemberBankCard card = memberBankCardMapper.selectById(cardId);
        if (card == null || !card.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现账户不存在或不属于该会员");
        }
        memberBankCardMapper.deleteById(cardId);
    }

    public List<AdminSubordinateVO> listAdminSubordinates(Long userId) {
        requireMember(userId);
        List<MemberAgentRelation> relations = memberAgentRelationMapper.selectList(
                new LambdaQueryWrapper<MemberAgentRelation>()
                        .eq(MemberAgentRelation::getAncestorId, userId)
                        .orderByAsc(MemberAgentRelation::getDistance)
                        .orderByDesc(MemberAgentRelation::getCreateTime)
        );
        if (relations.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> subIds = relations.stream().map(MemberAgentRelation::getUserId).distinct().toList();
        Map<Long, MemberUser> userMap = memberUserMapper.selectBatchIds(subIds).stream()
                .collect(Collectors.toMap(MemberUser::getId, u -> u));
        return relations.stream().map(rel -> {
            MemberUser sub = userMap.get(rel.getUserId());
            return new AdminSubordinateVO(
                    rel.getUserId(),
                    sub != null ? sub.getAccount() : "",
                    sub != null ? sub.getNickname() : "",
                    rel.getDistance(),
                    sub != null && sub.getVipLevel() != null ? sub.getVipLevel() : 0,
                    sub != null && sub.getStatus() != null ? sub.getStatus() : 1,
                    sub != null && sub.getCreateTime() != null ? sub.getCreateTime() : rel.getCreateTime()
            );
        }).toList();
    }

    private MemberUser requireMember(Long userId) {
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        return user;
    }

    @Override
    public List<Long> listDirectSubordinateIds(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return memberUserMapper.selectList(
                new LambdaQueryWrapper<MemberUser>()
                        .select(MemberUser::getId)
                        .eq(MemberUser::getParentId, userId)
                        .eq(MemberUser::getStatus, 1)
        ).stream().map(MemberUser::getId).toList();
    }

    private Long parsePositiveLong(String value) {
        if (!value.matches("^\\d+$")) {
            return null;
        }
        try {
            long id = Long.parseLong(value);
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private MemberProfileVO toProfileVO(MemberUser user) {
        MemberProfileVO vo = new MemberProfileVO(
                user.getId(),
                user.getAccount(),
                user.getNickname(),
                user.getStatus(),
                user.getIsTest() != null ? user.getIsTest() : 0,
                user.getCreateTime()
        );
        vo.setAvatar(StringUtils.hasText(user.getAvatar()) ? user.getAvatar() : "avatar-1");
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setTotpEnabled(user.getTotpEnabled() != null && user.getTotpEnabled() == 1);
        vo.setKycStatus(StringUtils.hasText(user.getKycStatus()) ? user.getKycStatus() : "UNSUBMITTED");
        vo.setGroupId(user.getGroupId() != null ? user.getGroupId() : 1L);
        return vo;
    }
}
