package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.KycAuditReq;
import com.gamenext.member.dto.KycSubmissionVO;
import com.gamenext.member.dto.KycSubmitReq;
import com.gamenext.member.dto.ResponsibleGamingUpdateReq;
import com.gamenext.member.dto.ResponsibleGamingVO;
import com.gamenext.member.entity.MemberKycSubmission;
import com.gamenext.member.entity.MemberResponsibleGaming;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberKycSubmissionMapper;
import com.gamenext.member.mapper.MemberResponsibleGamingMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberComplianceService {

    private static final String KEY_ENABLE_RG = "compliance_enable_responsible_gaming";
    private static final String KEY_REQUIRE_KYC_WITHDRAW = "compliance_require_kyc_for_withdraw";
    private static final String DEV_FALLBACK_PEPPER = "DEV_ONLY_KYC_PEPPER_DO_NOT_USE_IN_PROD";

    private static final Set<Integer> ALLOWED_COOLING_OFF_HOURS = Set.of(24, 72, 168, 720);
    private static final Set<Integer> ALLOWED_SELF_EXCLUDE_DAYS = Set.of(30, 90, 180, 365);
    private static final Set<String> ALLOWED_ID_TYPES = Set.of("ID_CARD", "PASSPORT", "DRIVER_LICENSE");
    private static final Set<String> ALLOWED_KYC_EXTS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> ALLOWED_KYC_MIMES = Set.of("image/jpeg", "image/jpg", "image/png", "image/webp");
    private static final long MAX_KYC_FILE_BYTES = 5L * 1024 * 1024;

    private final MemberResponsibleGamingMapper rgMapper;
    private final MemberKycSubmissionMapper kycMapper;
    private final MemberUserMapper memberUserMapper;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Value("${game-next.kyc.hash-pepper:}")
    private String kycHashPepper;

    @Value("${game-next.upload.dir:uploads}")
    private String uploadDir;

    @PostConstruct
    void warnIfDefaultPepper() {
        if (!StringUtils.hasText(kycHashPepper)) {
            log.warn("KYC_HASH_PEPPER 未配置，当前使用仅限开发/测试联调的 fallback 值；生产环境务必通过环境变量注入高强度随机密钥！");
        }
    }

    // ==================== 负责任博彩 ====================

    @Transactional(rollbackFor = Exception.class)
    public ResponsibleGamingVO getMyResponsibleGaming() {
        Long userId = SecurityUtils.getCurrentUserId();
        return toRgVO(loadAndPromotePendingLimits(userId, LocalDateTime.now(ZoneOffset.UTC)));
    }

    @Transactional(rollbackFor = Exception.class)
    public ResponsibleGamingVO updateMyResponsibleGaming(ResponsibleGamingUpdateReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberResponsibleGaming entity = loadAndPromotePendingLimits(userId, now);
        boolean isNew = (entity == null);
        final MemberResponsibleGaming target = isNew ? new MemberResponsibleGaming() : entity;
        if (isNew) {
            target.setUserId(userId);
        }

        // 计算合并后的目标限额（用于层级一致性校验）
        BigDecimal reqDaily = normalizePositiveOrNull(req.getDailyDepositLimit(), "每日充值限额");
        BigDecimal reqWeekly = normalizePositiveOrNull(req.getWeeklyDepositLimit(), "每周充值限额");
        BigDecimal reqMonthly = normalizePositiveOrNull(req.getMonthlyDepositLimit(), "每月充值限额");
        BigDecimal reqDailyLoss = normalizePositiveOrNull(req.getDailyLossLimit(), "每日亏损限额");

        BigDecimal checkDaily = reqDaily != null ? reqDaily : target.getDailyDepositLimit();
        BigDecimal checkWeekly = reqWeekly != null ? reqWeekly : target.getWeeklyDepositLimit();
        BigDecimal checkMonthly = reqMonthly != null ? reqMonthly : target.getMonthlyDepositLimit();
        validateDepositLimitHierarchy(checkDaily, checkWeekly, checkMonthly);

        Map<String, ResponsibleGamingVO.PendingLimitItem> pending = parsePendingLimits(target.getPendingLimitsJson());
        LocalDateTime promoteAt = now.plusHours(24);

        // 收紧立即生效，放宽延迟 24 小时惰性晋升
        applyLimitField("dailyDepositLimit", target.getDailyDepositLimit(), reqDaily,
                target::setDailyDepositLimit, pending, promoteAt, target);
        applyLimitField("weeklyDepositLimit", target.getWeeklyDepositLimit(), reqWeekly,
                target::setWeeklyDepositLimit, pending, promoteAt, target);
        applyLimitField("monthlyDepositLimit", target.getMonthlyDepositLimit(), reqMonthly,
                target::setMonthlyDepositLimit, pending, promoteAt, target);
        applyLimitField("dailyLossLimit", target.getDailyLossLimit(), reqDailyLoss,
                target::setDailyLossLimit, pending, promoteAt, target);

        // 冷静期：只允许延长，不可提前缩短
        if (req.getCoolingOffHours() != null) {
            if (!ALLOWED_COOLING_OFF_HOURS.contains(req.getCoolingOffHours())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "冷静期仅支持 24 / 72 / 168 / 720 小时");
            }
            LocalDateTime targetUntil = now.plusHours(req.getCoolingOffHours());
            if (target.getCoolingOffUntil() != null && target.getCoolingOffUntil().isAfter(targetUntil)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "冷静期生效期间不可提前缩短");
            }
            target.setCoolingOffUntil(targetUntil);
        }

        // 自我排除：只允许延长，不可提前缩短
        if (req.getSelfExcludeDays() != null) {
            if (!ALLOWED_SELF_EXCLUDE_DAYS.contains(req.getSelfExcludeDays())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "自我排除仅支持 30 / 90 / 180 / 365 天");
            }
            LocalDateTime targetUntil = now.plusDays(req.getSelfExcludeDays());
            if (target.getSelfExcludedUntil() != null && target.getSelfExcludedUntil().isAfter(targetUntil)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "自我排除期间不可提前缩短或解除");
            }
            target.setSelfExcludedUntil(targetUntil);
        }

        target.setPendingLimitsJson(writePendingLimits(pending));
        target.setUpdateTime(now);
        if (isNew) {
            rgMapper.insert(target);
        } else {
            rgMapper.updateById(target);
        }
        return toRgVO(target);
    }

    /**
     * 充值创建订单强拦截：冷静期/自我排除 40300，超日/周/月充值限额（含待审+已过）40001。
     */
    @Transactional(rollbackFor = Exception.class)
    public void checkDepositAllowed(Long userId, BigDecimal amount) {
        if (!isEnabled(KEY_ENABLE_RG, true)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberResponsibleGaming rg = loadAndPromotePendingLimits(userId, now);
        if (rg == null) {
            return;
        }
        assertNotInExclusion(rg, now);

        BigDecimal addAmt = amount == null ? BigDecimal.ZERO : amount;
        LocalDate today = now.toLocalDate();

        if (rg.getDailyDepositLimit() != null) {
            LocalDateTime dayStart = today.atStartOfDay();
            BigDecimal used = sumRechargeAmount(userId, dayStart);
            if (used.add(addAmt).compareTo(rg.getDailyDepositLimit()) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "超出您设置的每日充值限额 " + rg.getDailyDepositLimit().stripTrailingZeros().toPlainString());
            }
        }
        if (rg.getWeeklyDepositLimit() != null) {
            LocalDateTime weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
            BigDecimal used = sumRechargeAmount(userId, weekStart);
            if (used.add(addAmt).compareTo(rg.getWeeklyDepositLimit()) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "超出您设置的每周充值限额 " + rg.getWeeklyDepositLimit().stripTrailingZeros().toPlainString());
            }
        }
        if (rg.getMonthlyDepositLimit() != null) {
            LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
            BigDecimal used = sumRechargeAmount(userId, monthStart);
            if (used.add(addAmt).compareTo(rg.getMonthlyDepositLimit()) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "超出您设置的每月充值限额 " + rg.getMonthlyDepositLimit().stripTrailingZeros().toPlainString());
            }
        }
    }

    /**
     * 下注与进入真钱三方游戏强拦截：冷静期/自我排除 40300，超当日净亏损限额 40001。
     */
    @Transactional(rollbackFor = Exception.class)
    public void checkBetAllowed(Long userId) {
        if (!isEnabled(KEY_ENABLE_RG, true)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MemberResponsibleGaming rg = loadAndPromotePendingLimits(userId, now);
        if (rg == null) {
            return;
        }
        assertNotInExclusion(rg, now);

        if (rg.getDailyLossLimit() != null) {
            LocalDateTime dayStart = now.toLocalDate().atStartOfDay();
            BigDecimal netLoss = sumDailyNetLoss(userId, dayStart);
            if (netLoss.compareTo(rg.getDailyLossLimit()) >= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "已达到您设置的每日净亏损限额 " + rg.getDailyLossLimit().stripTrailingZeros().toPlainString() + "，今日暂停投注");
            }
        }
    }

    /**
     * 提现 KYC 强拦截：当 compliance_require_kyc_for_withdraw='1' 且会员 kyc_status != 'APPROVED' 抛 40001。
     */
    public void checkWithdrawKycAllowed(Long userId) {
        if (!isEnabled(KEY_REQUIRE_KYC_WITHDRAW, false)) {
            return;
        }
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null || !"APPROVED".equalsIgnoreCase(user.getKycStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "当前站点提现前须完成 KYC 实名认证并通过审核");
        }
    }

    // ==================== KYC 实名认证 ====================

    public Map<String, String> uploadKycImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "上传文件不能为空");
        }
        if (file.getSize() > MAX_KYC_FILE_BYTES) {
            throw new BizException(ErrorCode.PARAM_ERROR, "KYC 证件图片大小不能超过 5MB");
        }
        String ext = extractExtension(file.getOriginalFilename());
        if (!ALLOWED_KYC_EXTS.contains(ext)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅支持 jpg/jpeg/png/webp 格式图片");
        }
        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "缺少图片 MIME 类型");
        }
        String lowerCt = contentType.trim().toLowerCase(Locale.ROOT);
        int semi = lowerCt.indexOf(';');
        if (semi > 0) {
            lowerCt = lowerCt.substring(0, semi).trim();
        }
        if (!ALLOWED_KYC_MIMES.contains(lowerCt)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的图片 MIME 类型");
        }
        validateImageMagicBytes(file, ext);

        Long userId = SecurityUtils.getCurrentUserId();
        String fileName = userId + "_" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path baseDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("kyc");
        Path target = baseDir.resolve(fileName).normalize();
        if (!target.startsWith(baseDir)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法文件路径");
        }
        try {
            Files.createDirectories(baseDir);
            Files.write(target, file.getBytes());
        } catch (IOException ex) {
            log.error("KYC 图片保存失败: {}", ex.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "KYC 图片保存失败，请重试");
        }
        return Map.of("url", "/uploads/kyc/" + fileName);
    }

    public ResponseEntity<Resource> readKycFile(String rawPath, boolean adminAccess) {
        if (!StringUtils.hasText(rawPath)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件路径不能为空");
        }
        String cleaned = rawPath.trim();
        if (cleaned.contains("..") || cleaned.contains("\\") || cleaned.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7F)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法文件路径");
        }
        if (cleaned.startsWith("/uploads/kyc/")) {
            cleaned = cleaned.substring("/uploads/kyc/".length());
        } else if (cleaned.startsWith("uploads/kyc/")) {
            cleaned = cleaned.substring("uploads/kyc/".length());
        }
        if (!StringUtils.hasText(cleaned) || cleaned.contains("/")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法 KYC 文件名");
        }
        String ext = extractExtension(cleaned);
        if (!ALLOWED_KYC_EXTS.contains(ext)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的图片格式");
        }

        if (!adminAccess) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            String canonicalUrl = "/uploads/kyc/" + cleaned;
            boolean ownByPrefix = cleaned.startsWith(currentUserId + "_");
            boolean ownBySubmission = false;
            if (!ownByPrefix) {
                Long cnt = kycMapper.selectCount(
                        new LambdaQueryWrapper<MemberKycSubmission>()
                                .eq(MemberKycSubmission::getUserId, currentUserId)
                                .and(w -> w.eq(MemberKycSubmission::getFrontImageUrl, canonicalUrl)
                                        .or().eq(MemberKycSubmission::getBackImageUrl, canonicalUrl)
                                        .or().eq(MemberKycSubmission::getSelfieUrl, canonicalUrl))
                );
                ownBySubmission = (cnt != null && cnt > 0);
            }
            if (!ownByPrefix && !ownBySubmission) {
                throw new org.springframework.security.access.AccessDeniedException("无权访问该 KYC 证件文件");
            }
        }

        Path baseDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("kyc");
        Path target = baseDir.resolve(cleaned).normalize();
        if (!target.startsWith(baseDir)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法文件路径");
        }
        if (!Files.isRegularFile(target)) {
            throw new BizException(ErrorCode.NOT_FOUND, "KYC 文件不存在");
        }

        MediaType mediaType = switch (ext) {
            case "png" -> MediaType.IMAGE_PNG;
            case "webp" -> MediaType.parseMediaType("image/webp");
            default -> MediaType.IMAGE_JPEG;
        };
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(target));
    }

    public KycSubmissionVO getMyLatestKyc() {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberKycSubmission latest = kycMapper.selectOne(
                new LambdaQueryWrapper<MemberKycSubmission>()
                        .eq(MemberKycSubmission::getUserId, userId)
                        .orderByDesc(MemberKycSubmission::getId)
                        .last("LIMIT 1")
        );
        if (latest == null) {
            return null;
        }
        return toKycVO(latest, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public KycSubmissionVO submitKyc(KycSubmitReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }

        // 检查当前是否已有待审或已通过记录
        String currentStatus = user.getKycStatus();
        if (MemberKycSubmission.STATUS_PENDING.equalsIgnoreCase(currentStatus)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "您已提交 KYC 认证申请，请等待审核结果");
        }
        if (MemberKycSubmission.STATUS_APPROVED.equalsIgnoreCase(currentStatus)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "您已通过 KYC 实名认证，无需重复提交");
        }

        String idType = req.getIdType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_ID_TYPES.contains(idType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "证件类型仅支持 ID_CARD / PASSPORT / DRIVER_LICENSE");
        }
        String frontUrl = validateKycImageUrl(req.getFrontImageUrl(), "证件正面照", true);
        String backUrl = validateKycImageUrl(req.getBackImageUrl(), "证件背面照", false);
        String selfieUrl = validateKycImageUrl(req.getSelfieUrl(), "手持自拍照", false);

        String normalizedId = req.getIdNumber().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        if (normalizedId.length() < 4) {
            throw new BizException(ErrorCode.PARAM_ERROR, "证件号码格式非法");
        }
        String idHash = hashIdNumber(idType, normalizedId);

        // 查重：不允许同一证件号关联多个有效（PENDING/APPROVED）认证记录，也不允许复用他人已提交记录
        Long dupCount = kycMapper.selectCount(
                new LambdaQueryWrapper<MemberKycSubmission>()
                        .eq(MemberKycSubmission::getIdNumberHash, idHash)
                        .in(MemberKycSubmission::getStatus,
                                MemberKycSubmission.STATUS_PENDING,
                                MemberKycSubmission.STATUS_APPROVED)
        );
        if (dupCount != null && dupCount > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "该证件号码已被使用或正在审核中");
        }

        String masked = maskIdNumber(normalizedId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        MemberKycSubmission entity = new MemberKycSubmission();
        entity.setUserId(userId);
        entity.setRealName(req.getRealName().trim());
        entity.setIdType(idType);
        entity.setIdNumberMasked(masked);
        entity.setIdNumberHash(idHash);
        entity.setFrontImageUrl(frontUrl);
        entity.setBackImageUrl(backUrl);
        entity.setSelfieUrl(selfieUrl);
        entity.setStatus(MemberKycSubmission.STATUS_PENDING);
        entity.setRejectReason("");
        entity.setCreateTime(now);
        kycMapper.insert(entity);

        memberUserMapper.update(null, new LambdaUpdateWrapper<MemberUser>()
                .eq(MemberUser::getId, userId)
                .set(MemberUser::getKycStatus, MemberKycSubmission.STATUS_PENDING)
                .set(MemberUser::getUpdateTime, now));

        return toKycVO(entity, user.getAccount());
    }

    public PageResult<KycSubmissionVO> pageAdminKyc(String status, Long userId, String keyword, long pageNo, long pageSize) {
        String normStatus = StringUtils.hasText(status) ? status.trim().toUpperCase(Locale.ROOT) : null;
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        List<Long> matchUserIds = null;
        if (kw != null) {
            matchUserIds = memberUserMapper.selectList(
                    new LambdaQueryWrapper<MemberUser>()
                            .select(MemberUser::getId)
                            .like(MemberUser::getAccount, kw)
            ).stream().map(MemberUser::getId).toList();
        }
        final List<Long> accountUserIds = matchUserIds;
        LambdaQueryWrapper<MemberKycSubmission> wrapper = new LambdaQueryWrapper<MemberKycSubmission>()
                .eq(normStatus != null, MemberKycSubmission::getStatus, normStatus)
                .eq(userId != null, MemberKycSubmission::getUserId, userId)
                .orderByDesc(MemberKycSubmission::getId);
        if (kw != null) {
            if (accountUserIds != null && !accountUserIds.isEmpty()) {
                wrapper.and(w -> w.in(MemberKycSubmission::getUserId, accountUserIds)
                        .or()
                        .like(MemberKycSubmission::getRealName, kw));
            } else {
                wrapper.like(MemberKycSubmission::getRealName, kw);
            }
        }
        Page<MemberKycSubmission> page = kycMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<MemberKycSubmission> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        List<Long> userIds = records.stream().map(MemberKycSubmission::getUserId).distinct().toList();
        Map<Long, String> accountMap = memberUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(MemberUser::getId, MemberUser::getAccount));
        List<KycSubmissionVO> vos = records.stream()
                .map(r -> toKycVO(r, accountMap.getOrDefault(r.getUserId(), "")))
                .toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditKyc(Long id, KycAuditReq req) {
        String decision = req.getDecision().trim().toUpperCase(Locale.ROOT);
        if (!MemberKycSubmission.STATUS_APPROVED.equals(decision)
                && !MemberKycSubmission.STATUS_REJECTED.equals(decision)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审核结果仅支持 APPROVED 或 REJECTED");
        }
        String rejectReason = req.getRejectReason() == null ? "" : req.getRejectReason().trim();
        if (MemberKycSubmission.STATUS_REJECTED.equals(decision) && !StringUtils.hasText(rejectReason)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "驳回时必须填写驳回原因");
        }
        MemberKycSubmission existing = kycMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "KYC 申请记录不存在");
        }

        Long reviewerId = SecurityUtils.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // CAS 并发防双审
        int updated = kycMapper.update(null, new LambdaUpdateWrapper<MemberKycSubmission>()
                .eq(MemberKycSubmission::getId, id)
                .eq(MemberKycSubmission::getStatus, MemberKycSubmission.STATUS_PENDING)
                .set(MemberKycSubmission::getStatus, decision)
                .set(MemberKycSubmission::getRejectReason,
                        MemberKycSubmission.STATUS_REJECTED.equals(decision) ? rejectReason : "")
                .set(MemberKycSubmission::getReviewerId, reviewerId)
                .set(MemberKycSubmission::getReviewTime, now));
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该 KYC 申请已被处理，请勿重复审核");
        }

        memberUserMapper.update(null, new LambdaUpdateWrapper<MemberUser>()
                .eq(MemberUser::getId, existing.getUserId())
                .set(MemberUser::getKycStatus, decision)
                .set(MemberUser::getUpdateTime, now));
    }

    // ==================== 内部工具方法 ====================

    private MemberResponsibleGaming loadAndPromotePendingLimits(Long userId, LocalDateTime now) {
        MemberResponsibleGaming entity = rgMapper.selectById(userId);
        if (entity == null || !StringUtils.hasText(entity.getPendingLimitsJson())) {
            return entity;
        }
        Map<String, ResponsibleGamingVO.PendingLimitItem> pending = parsePendingLimits(entity.getPendingLimitsJson());
        if (pending.isEmpty()) {
            return entity;
        }
        boolean changed = false;
        var it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            ResponsibleGamingVO.PendingLimitItem item = entry.getValue();
            if (item != null && item.getEffectiveAt() != null && !item.getEffectiveAt().isAfter(now)) {
                switch (entry.getKey()) {
                    case "dailyDepositLimit" -> entity.setDailyDepositLimit(item.getValue());
                    case "weeklyDepositLimit" -> entity.setWeeklyDepositLimit(item.getValue());
                    case "monthlyDepositLimit" -> entity.setMonthlyDepositLimit(item.getValue());
                    case "dailyLossLimit" -> entity.setDailyLossLimit(item.getValue());
                    default -> {
                    }
                }
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            entity.setPendingLimitsJson(writePendingLimits(pending));
            entity.setUpdateTime(now);
            rgMapper.updateById(entity);
        }
        return entity;
    }

    private void applyLimitField(String fieldName,
                                 BigDecimal currentVal,
                                 BigDecimal incomingVal,
                                 java.util.function.Consumer<BigDecimal> setter,
                                 Map<String, ResponsibleGamingVO.PendingLimitItem> pending,
                                 LocalDateTime promoteAt,
                                 MemberResponsibleGaming entity) {
        if (incomingVal == null) {
            return;
        }
        if (currentVal == null || incomingVal.compareTo(currentVal) <= 0) {
            // 首次设置或收紧：立即生效，并移除该字段待生效的放宽记录
            setter.accept(incomingVal);
            pending.remove(fieldName);
        } else {
            // 放宽：延迟 24 小时生效
            pending.put(fieldName, ResponsibleGamingVO.PendingLimitItem.builder()
                    .value(incomingVal)
                    .effectiveAt(promoteAt)
                    .build());
        }
    }

    private void validateDepositLimitHierarchy(BigDecimal daily, BigDecimal weekly, BigDecimal monthly) {
        if (daily != null && weekly != null && daily.compareTo(weekly) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "每日充值限额不能大于每周充值限额");
        }
        if (weekly != null && monthly != null && weekly.compareTo(monthly) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "每周充值限额不能大于每月充值限额");
        }
        if (daily != null && monthly != null && daily.compareTo(monthly) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "每日充值限额不能大于每月充值限额");
        }
    }

    private BigDecimal normalizePositiveOrNull(BigDecimal val, String label) {
        if (val == null) {
            return null;
        }
        if (val.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "必须大于 0");
        }
        return val;
    }

    private void assertNotInExclusion(MemberResponsibleGaming rg, LocalDateTime now) {
        if (rg.getSelfExcludedUntil() != null && rg.getSelfExcludedUntil().isAfter(now)) {
            throw new BizException(ErrorCode.FORBIDDEN, "您的账户处于自我排除期，暂不可进行充值或投注");
        }
        if (rg.getCoolingOffUntil() != null && rg.getCoolingOffUntil().isAfter(now)) {
            throw new BizException(ErrorCode.FORBIDDEN, "您的账户处于冷静期，暂不可进行充值或投注");
        }
    }

    private BigDecimal sumRechargeAmount(Long userId, LocalDateTime sinceUtc) {
        BigDecimal sum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM finance_recharge_order WHERE user_id = ? AND status IN (0, 1) AND create_time >= ?",
                BigDecimal.class, userId, sinceUtc
        );
        return sum == null ? BigDecimal.ZERO : sum;
    }

    private BigDecimal sumDailyNetLoss(Long userId, LocalDateTime sinceUtc) {
        // 仅统计已结算注单：game_lottery_bet status IN (1中奖,2未中奖)，game_third_round status = 1已结算
        // （本仓库所有真实 Seamless 三方注单与模拟局均统一落库 game_third_round，不存在独立的 game_third_bet 表）
        BigDecimal lotteryLoss = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(bet_amount - win_amount), 0) FROM game_lottery_bet "
                        + "WHERE user_id = ? AND status IN (1, 2) AND COALESCE(settle_time, create_time) >= ?",
                BigDecimal.class, userId, sinceUtc
        );
        BigDecimal thirdLoss = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(bet_amount - win_amount), 0) FROM game_third_round "
                        + "WHERE user_id = ? AND status = 1 AND COALESCE(settle_time, create_time) >= ?",
                BigDecimal.class, userId, sinceUtc
        );
        BigDecimal total = (lotteryLoss == null ? BigDecimal.ZERO : lotteryLoss)
                .add(thirdLoss == null ? BigDecimal.ZERO : thirdLoss);
        return total.compareTo(BigDecimal.ZERO) > 0 ? total : BigDecimal.ZERO;
    }

    private String validateKycImageUrl(String raw, String label, boolean required) {
        if (!StringUtils.hasText(raw)) {
            if (required) {
                throw new BizException(ErrorCode.PARAM_ERROR, label + "不能为空");
            }
            return "";
        }
        String url = raw.trim();
        if (url.contains("..") || url.contains("\\") || url.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7F)) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "路径非法");
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("vbscript:") || lower.startsWith("file:")) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "协议非法");
        }
        // 允许站内 /uploads/
        if (url.startsWith("/uploads/") && !url.startsWith("//")) {
            return url;
        }
        // 仅允许与 storage_cdn_base_url 同源的 https:// URL
        String cdnBase = sysConfigQueryApi.getString("storage_cdn_base_url", "");
        if (StringUtils.hasText(cdnBase) && lower.startsWith("https://")) {
            try {
                URI targetUri = URI.create(url);
                URI cdnUri = URI.create(cdnBase.trim());
                if ("https".equalsIgnoreCase(targetUri.getScheme())
                        && targetUri.getHost() != null
                        && targetUri.getHost().equalsIgnoreCase(cdnUri.getHost())
                        && targetUri.getPort() == cdnUri.getPort()) {
                    return url;
                }
            } catch (Exception ignored) {
            }
        }
        throw new BizException(ErrorCode.PARAM_ERROR, label + "仅允许使用站内上传地址（/uploads/）或同源 CDN HTTPS 地址");
    }

    private String hashIdNumber(String idType, String normalizedId) {
        String pepper = StringUtils.hasText(kycHashPepper) ? kycHashPepper.trim() : DEV_FALLBACK_PEPPER;
        String raw = pepper + ":" + idType + ":" + normalizedId;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "证件摘要计算失败");
        }
    }

    public static String maskIdNumber(String normalizedId) {
        if (!StringUtils.hasText(normalizedId)) {
            return "****";
        }
        int len = normalizedId.length();
        if (len <= 4) {
            return "****";
        }
        if (len <= 6) {
            return normalizedId.substring(0, 1) + "****" + normalizedId.substring(len - 1);
        }
        return normalizedId.substring(0, 3) + "****" + normalizedId.substring(len - 4);
    }

    private String extractExtension(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
    }

    private void validateImageMagicBytes(MultipartFile file, String ext) {
        byte[] header = new byte[12];
        int read;
        try (var in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "无法读取上传文件内容");
        }
        if (read < 4) {
            throw new BizException(ErrorCode.PARAM_ERROR, "无效的图片文件");
        }
        boolean ok = switch (ext) {
            case "png" -> read >= 8 && (header[0] & 0xFF) == 0x89 && header[1] == 0x50
                    && header[2] == 0x4E && header[3] == 0x47;
            case "jpg", "jpeg" -> (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF;
            case "webp" -> read >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
            default -> false;
        };
        if (!ok) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件内容与扩展名不匹配，请上传真实图片");
        }
    }

    private Map<String, ResponsibleGamingVO.PendingLimitItem> parsePendingLimits(String json) {
        if (!StringUtils.hasText(json)) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, ResponsibleGamingVO.PendingLimitItem> parsed = objectMapper.readValue(json, new TypeReference<>() {});
            return parsed == null ? new LinkedHashMap<>() : new LinkedHashMap<>(parsed);
        } catch (Exception ex) {
            log.warn("解析负责任博彩 pending_limits_json 失败: {}", ex.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private String writePendingLimits(Map<String, ResponsibleGamingVO.PendingLimitItem> map) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            return null;
        }
    }

    private boolean isEnabled(String key, boolean fallback) {
        String raw = sysConfigQueryApi.getString(key, fallback ? "1" : "0");
        return "1".equals(raw) || "true".equalsIgnoreCase(raw);
    }

    private ResponsibleGamingVO toRgVO(MemberResponsibleGaming e) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        boolean enabled = isEnabled(KEY_ENABLE_RG, true);
        if (e == null) {
            return ResponsibleGamingVO.builder()
                    .enabled(enabled)
                    .restricted(false)
                    .pendingLimits(Map.of())
                    .build();
        }
        boolean restricted = (e.getSelfExcludedUntil() != null && e.getSelfExcludedUntil().isAfter(now))
                || (e.getCoolingOffUntil() != null && e.getCoolingOffUntil().isAfter(now));
        return ResponsibleGamingVO.builder()
                .enabled(enabled)
                .dailyDepositLimit(e.getDailyDepositLimit())
                .weeklyDepositLimit(e.getWeeklyDepositLimit())
                .monthlyDepositLimit(e.getMonthlyDepositLimit())
                .dailyLossLimit(e.getDailyLossLimit())
                .coolingOffUntil(e.getCoolingOffUntil())
                .selfExcludedUntil(e.getSelfExcludedUntil())
                .restricted(restricted)
                .pendingLimits(parsePendingLimits(e.getPendingLimitsJson()))
                .updateTime(e.getUpdateTime())
                .build();
    }

    private KycSubmissionVO toKycVO(MemberKycSubmission e, String account) {
        return KycSubmissionVO.builder()
                .id(e.getId())
                .userId(e.getUserId())
                .account(account)
                .realName(e.getRealName())
                .idType(e.getIdType())
                .idNumberMasked(e.getIdNumberMasked())
                .frontImageUrl(e.getFrontImageUrl())
                .backImageUrl(e.getBackImageUrl())
                .selfieUrl(e.getSelfieUrl())
                .status(e.getStatus())
                .rejectReason(e.getRejectReason())
                .reviewerId(e.getReviewerId())
                .reviewTime(e.getReviewTime())
                .createTime(e.getCreateTime())
                .build();
    }
}
