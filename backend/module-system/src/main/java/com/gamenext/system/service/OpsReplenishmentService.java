package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.OpsReplenishmentRecord;
import com.gamenext.system.entity.OpsWorkOrderConfig;
import com.gamenext.system.mapper.OpsReplenishmentRecordMapper;
import com.gamenext.system.mapper.OpsWorkOrderConfigMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OpsReplenishmentService {

    public static final String BIZ_UTR_REPLENISH = "UTR_REPLENISH";

    private final OpsReplenishmentRecordMapper replenishmentMapper;
    private final OpsWorkOrderConfigMapper workOrderConfigMapper;
    private final MemberQueryApi memberQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final PlatformTransactionManager transactionManager;

    public ReplenishmentPageResp pageReplenishments(ReplenishmentPageQuery query) {
        LambdaQueryWrapper<OpsReplenishmentRecord> wrapper = new LambdaQueryWrapper<OpsReplenishmentRecord>()
                .eq(StringUtils.hasText(query.getStatus()), OpsReplenishmentRecord::getStatus,
                        query.getStatus() == null ? null : query.getStatus().trim().toUpperCase())
                .eq(StringUtils.hasText(query.getUtrNo()), OpsReplenishmentRecord::getUtrNo,
                        query.getUtrNo() == null ? null : query.getUtrNo().trim())
                .like(StringUtils.hasText(query.getUsername()), OpsReplenishmentRecord::getUsername,
                        query.getUsername() == null ? null : query.getUsername().trim())
                .orderByDesc(OpsReplenishmentRecord::getId);

        Page<OpsReplenishmentRecord> page = replenishmentMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );

        Long pendingCountObj = replenishmentMapper.selectCount(
                new LambdaQueryWrapper<OpsReplenishmentRecord>()
                        .eq(OpsReplenishmentRecord::getStatus, OpsReplenishmentRecord.STATUS_PENDING)
        );
        long pendingCount = pendingCountObj != null ? pendingCountObj : 0L;

        BigDecimal approvedAmount = replenishmentMapper.sumApprovedAmount();
        if (approvedAmount == null) {
            approvedAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }

        LocalDateTime todayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay();
        Long todayCountObj = replenishmentMapper.selectCount(
                new LambdaQueryWrapper<OpsReplenishmentRecord>()
                        .ge(OpsReplenishmentRecord::getCreateTime, todayStart)
        );
        long todayCount = todayCountObj != null ? todayCountObj : 0L;

        return new ReplenishmentPageResp(
                page.getRecords(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                pendingCount,
                approvedAmount,
                todayCount
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsReplenishmentRecord createReplenishment(ReplenishmentCreateReq req) {
        if (req == null || !StringUtils.hasText(req.getUtrNo())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "UTR 流水号不能为空");
        }
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "补单金额必须大于 0");
        }

        MemberBriefDTO member = null;
        if (req.getUserId() != null && req.getUserId() > 0) {
            member = memberQueryApi.batchGetMembers(List.of(req.getUserId())).get(req.getUserId());
        }
        if (member == null && StringUtils.hasText(req.getUsername())) {
            member = memberQueryApi.findByAccount(req.getUsername().trim());
        }
        if (member == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return insertReplenishmentRecord(member, req, resolveOperator(), now);
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsReplenishmentRecord createH5Replenishment(ReplenishmentCreateReq req) {
        if (req == null || !StringUtils.hasText(req.getUtrNo())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "UTR 流水号不能为空");
        }
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "补单金额必须大于 0");
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        MemberBriefDTO member = memberQueryApi.getRequiredActiveMember(currentUserId);
        return insertReplenishmentRecord(member, req, member.getAccount(), LocalDateTime.now(ZoneOffset.UTC));
    }

    public PageResult<OpsReplenishmentRecord> pageH5Replenishments(PageQuery query) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        Page<OpsReplenishmentRecord> page = replenishmentMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<OpsReplenishmentRecord>()
                        .eq(OpsReplenishmentRecord::getUserId, currentUserId)
                        .orderByDesc(OpsReplenishmentRecord::getId)
        );
        return PageResult.of(page);
    }

    private OpsReplenishmentRecord insertReplenishmentRecord(MemberBriefDTO member,
                                                             ReplenishmentCreateReq req,
                                                             String submitBy,
                                                             LocalDateTime now) {
        OpsReplenishmentRecord record = new OpsReplenishmentRecord();
        record.setReplenishNo(nextReplenishNo());
        record.setRechargeOrderNo(StringUtils.hasText(req.getRechargeOrderNo()) ? req.getRechargeOrderNo().trim() : "");
        record.setUserId(member.getId());
        record.setUsername(member.getAccount());
        record.setUtrNo(req.getUtrNo().trim());
        record.setChannelCode(StringUtils.hasText(req.getChannelCode()) ? req.getChannelCode().trim().toUpperCase() : "");
        record.setAmount(req.getAmount().setScale(4, RoundingMode.HALF_UP));
        record.setProofUrl(StringUtils.hasText(req.getProofUrl()) ? req.getProofUrl().trim() : "");
        record.setStatus(OpsReplenishmentRecord.STATUS_PENDING);
        record.setSubmitBy(submitBy);
        record.setAuditRemark("");
        record.setCreateTime(now);
        replenishmentMapper.insert(record);
        return record;
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditReplenishment(Long id, ReplenishmentAuditReq req) {
        if (req == null || !StringUtils.hasText(req.getAction())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审核动作不能为空");
        }
        String action = req.getAction().trim().toUpperCase();
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审核动作仅支持 APPROVE 或 REJECT");
        }

        OpsReplenishmentRecord record = replenishmentMapper.selectById(id);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "补单记录不存在");
        }
        if (!OpsReplenishmentRecord.STATUS_PENDING.equals(record.getStatus())) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该补单记录已审核");
        }

        String newStatus = "APPROVE".equals(action)
                ? OpsReplenishmentRecord.STATUS_APPROVED
                : OpsReplenishmentRecord.STATUS_REJECTED;
        String auditBy = resolveOperator();
        String auditRemark = StringUtils.hasText(req.getAuditRemark()) ? req.getAuditRemark().trim() : "";
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = replenishmentMapper.auditIfPending(id, newStatus, auditBy, auditRemark, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该补单记录已被其他操作员审核");
        }

        if ("APPROVE".equals(action)) {
            walletMutationApi.creditBonus(
                    record.getUserId(),
                    BIZ_UTR_REPLENISH,
                    record.getReplenishNo(),
                    record.getAmount(),
                    BigDecimal.ZERO,
                    "UTR掉单补单入账：" + record.getUtrNo()
            );
        }
    }

    public BatchActionResultVO batchAuditReplenishments(ReplenishmentBatchAuditReq req) {
        if (req.getIds() == null || req.getIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要处理的补单记录");
        }
        if (req.getIds().size() > 100) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单次批量操作最多支持 100 条");
        }
        String action = req.getAction().trim().toUpperCase();
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审核动作仅支持 APPROVE 或 REJECT");
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        List<BatchActionResultVO.ItemResult> results = new ArrayList<>();
        for (Long id : req.getIds()) {
            try {
                txTemplate.executeWithoutResult(status -> {
                    ReplenishmentAuditReq single = new ReplenishmentAuditReq();
                    single.setAction(action);
                    single.setAuditRemark(req.getAuditRemark());
                    auditReplenishment(id, single);
                });
                results.add(BatchActionResultVO.ItemResult.ok(id, "处理成功"));
            } catch (Exception ex) {
                results.add(BatchActionResultVO.ItemResult.fail(id, ex.getMessage()));
            }
        }
        return BatchActionResultVO.of(results);
    }

    public void exportReplenishmentsCsv(ReplenishmentPageQuery query, HttpServletResponse response) throws IOException {
        String status = StringUtils.hasText(query.getStatus()) ? query.getStatus().trim().toUpperCase() : null;
        String utrNo = StringUtils.hasText(query.getUtrNo()) ? query.getUtrNo().trim() : null;
        String username = StringUtils.hasText(query.getUsername()) ? query.getUsername().trim() : null;
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));

        List<String> headers = List.of("补单单号", "原充值单号", "会员ID", "会员账号", "UTR流水号", "通道编码", "金额", "状态", "提交人", "审核人", "审核备注", "提交时间", "审核时间");
        CsvExportHelper.writeBatchedCsv(
                response,
                "replenishments.csv",
                headers,
                pageNo -> {
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    return replenishmentMapper.selectList(
                            new LambdaQueryWrapper<OpsReplenishmentRecord>()
                                    .eq(status != null, OpsReplenishmentRecord::getStatus, status)
                                    .eq(utrNo != null, OpsReplenishmentRecord::getUtrNo, utrNo)
                                    .like(username != null, OpsReplenishmentRecord::getUsername, username)
                                    .orderByDesc(OpsReplenishmentRecord::getId)
                                    .last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset)
                    );
                },
                r -> List.of(
                        r.getReplenishNo(),
                        r.getRechargeOrderNo(),
                        r.getUserId(),
                        r.getUsername(),
                        r.getUtrNo(),
                        r.getChannelCode(),
                        r.getAmount() == null ? "0" : r.getAmount().toPlainString(),
                        r.getStatus(),
                        r.getSubmitBy(),
                        r.getAuditBy(),
                        r.getAuditRemark(),
                        CsvExportHelper.formatTime(r.getCreateTime(), siteZone),
                        CsvExportHelper.formatTime(r.getAuditTime(), siteZone)
                )
        );
    }

    // ==================== 工单分类与 SLA 配置 ====================

    public List<OpsWorkOrderConfig> listWorkOrderConfigs() {
        return workOrderConfigMapper.selectList(
                new LambdaQueryWrapper<OpsWorkOrderConfig>()
                        .orderByAsc(OpsWorkOrderConfig::getSortOrder)
                        .orderByAsc(OpsWorkOrderConfig::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsWorkOrderConfig saveWorkOrderConfig(WorkOrderConfigSaveReq req) {
        String code = req.getCategoryCode().trim().toUpperCase();
        String name = req.getCategoryName().trim();
        int sla = req.getSlaMinutes() != null ? req.getSlaMinutes() : 30;
        String autoReply = req.getAutoReply() != null ? req.getAutoReply().trim() : "";
        int sortOrder = req.getSortOrder() != null ? req.getSortOrder() : 0;
        int status = req.getStatus() != null ? req.getStatus() : 1;

        if (req.getId() != null) {
            OpsWorkOrderConfig existing = workOrderConfigMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "工单配置不存在");
            }
            existing.setCategoryCode(code);
            existing.setCategoryName(name);
            existing.setSlaMinutes(sla);
            existing.setAutoReply(autoReply);
            existing.setSortOrder(sortOrder);
            existing.setStatus(status);
            try {
                workOrderConfigMapper.updateById(existing);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "工单分类编码已存在: " + code);
            }
            return existing;
        }

        OpsWorkOrderConfig cfg = new OpsWorkOrderConfig();
        cfg.setCategoryCode(code);
        cfg.setCategoryName(name);
        cfg.setSlaMinutes(sla);
        cfg.setAutoReply(autoReply);
        cfg.setSortOrder(sortOrder);
        cfg.setStatus(status);
        cfg.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            workOrderConfigMapper.insert(cfg);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "工单分类编码已存在: " + code);
        }
        return cfg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteWorkOrderConfig(Long id) {
        OpsWorkOrderConfig existing = workOrderConfigMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单配置不存在");
        }
        workOrderConfigMapper.deleteById(id);
    }

    private String nextReplenishNo() {
        return "RPL" + System.currentTimeMillis() + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private String resolveOperator() {
        try {
            return SecurityUtils.getCurrentAccount();
        } catch (Exception ignored) {
            return "admin";
        }
    }
}
