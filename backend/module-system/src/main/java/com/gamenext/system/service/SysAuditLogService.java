package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.audit.AuditLogRecord;
import com.gamenext.common.audit.AuditLogWriterApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.audit.ConfigRollbackHandler;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.common.util.TotpUtils;
import com.gamenext.system.dto.AuditLogDiffVO;
import com.gamenext.system.dto.AuditLogRollbackReq;
import com.gamenext.system.dto.AuditLogRollbackRespVO;
import com.gamenext.system.dto.SysAuditLogPageQuery;
import com.gamenext.system.dto.SysAuditLogVO;
import com.gamenext.system.entity.SysAuditLog;
import com.gamenext.system.entity.SysUser;
import com.gamenext.system.mapper.SysAuditLogMapper;
import com.gamenext.system.mapper.SysUserMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class SysAuditLogService implements AuditLogWriterApi {

    private final SysAuditLogMapper sysAuditLogMapper;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysUserMapper sysUserMapper;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<ConfigRollbackHandler> rollbackHandlersProvider;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void write(AuditLogRecord record) {
        writeAndReturnId(record);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Long writeAndReturnId(AuditLogRecord record) {
        if (record == null) {
            return null;
        }
        SysAuditLog entity = new SysAuditLog();
        entity.setOperatorId(record.getOperatorId());
        entity.setOperatorName(safeString(record.getOperatorName()));
        entity.setModule(safeString(record.getModule()));
        entity.setAction(safeString(record.getAction()));
        entity.setTargetType(StringUtils.hasText(record.getTargetType()) ? record.getTargetType().trim() : null);
        entity.setTargetId(safeString(record.getTargetId()));
        entity.setRequestMethod(safeString(record.getRequestMethod()));
        entity.setRequestUri(safeString(record.getRequestUri()));
        entity.setRequestParams(record.getRequestParams());
        entity.setBeforeJson(record.getBeforeJson());
        entity.setAfterJson(record.getAfterJson());
        entity.setRollbackOfId(record.getRollbackOfId());
        entity.setClientIp(safeString(record.getClientIp()));
        entity.setStatus(record.getStatus() != null ? record.getStatus() : 1);
        entity.setErrorMsg(safeString(record.getErrorMsg()));
        entity.setCostMs(record.getCostMs() != null ? record.getCostMs() : 0L);
        entity.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysAuditLogMapper.insert(entity);
        return entity.getId();
    }

    public PageResult<SysAuditLogVO> pageAuditLogs(SysAuditLogPageQuery query) {
        String operatorName = StringUtils.hasText(query.getOperatorName()) ? query.getOperatorName().trim() : null;
        String module = StringUtils.hasText(query.getModule()) ? query.getModule().trim() : null;
        String targetType = StringUtils.hasText(query.getTargetType()) ? query.getTargetType().trim().toUpperCase(Locale.ROOT) : null;
        String targetId = StringUtils.hasText(query.getTargetId()) ? query.getTargetId().trim() : null;
        Integer status = query.getStatus();
        Boolean hasSnapshot = query.getHasSnapshot();

        LambdaQueryWrapper<SysAuditLog> wrapper = new LambdaQueryWrapper<SysAuditLog>()
                .like(operatorName != null, SysAuditLog::getOperatorName, operatorName)
                .eq(module != null, SysAuditLog::getModule, module)
                .eq(targetType != null, SysAuditLog::getTargetType, targetType)
                .eq(targetId != null, SysAuditLog::getTargetId, targetId)
                .eq(status != null, SysAuditLog::getStatus, status)
                .isNotNull(Boolean.TRUE.equals(hasSnapshot), SysAuditLog::getBeforeJson)
                .isNull(Boolean.FALSE.equals(hasSnapshot), SysAuditLog::getBeforeJson)
                .orderByDesc(SysAuditLog::getId);

        Page<SysAuditLog> page = sysAuditLogMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<SysAuditLogVO> vos = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public AuditLogDiffVO getDiff(Long id) {
        SysAuditLog entity = sysAuditLogMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "审计日志不存在");
        }
        String sanitizedBefore = AuditSnapshotSanitizer.sanitizeJsonString(objectMapper, entity.getBeforeJson());
        String sanitizedAfter = AuditSnapshotSanitizer.sanitizeJsonString(objectMapper, entity.getAfterJson());

        List<AuditLogDiffVO.DiffFieldItem> diffs = computeDiffs(sanitizedBefore, sanitizedAfter);
        Set<String> preservedSet = new LinkedHashSet<>();
        preservedSet.addAll(AuditSnapshotSanitizer.collectMaskedKeys(objectMapper, sanitizedBefore));
        preservedSet.addAll(AuditSnapshotSanitizer.collectMaskedKeys(objectMapper, sanitizedAfter));

        boolean hasHandler = findHandler(entity.getTargetType()) != null;
        boolean canRollback = hasHandler
                && StringUtils.hasText(entity.getBeforeJson())
                && Integer.valueOf(1).equals(entity.getStatus());

        return AuditLogDiffVO.builder()
                .id(entity.getId())
                .targetType(entity.getTargetType())
                .targetId(entity.getTargetId())
                .action(entity.getAction())
                .operatorName(entity.getOperatorName())
                .createTime(entity.getCreateTime())
                .rollbackOfId(entity.getRollbackOfId())
                .canRollback(canRollback)
                .beforeJson(sanitizedBefore)
                .afterJson(sanitizedAfter)
                .diffs(diffs)
                .preservedSecretKeys(new ArrayList<>(preservedSet))
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AuditLogRollbackRespVO rollback(Long id, AuditLogRollbackReq req) {
        if (req == null || !Boolean.TRUE.equals(req.getConfirm())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请明确勾选二次确认（confirm=true）后再执行回滚");
        }
        SysAuditLog entity = sysAuditLogMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "审计日志不存在");
        }
        if (!StringUtils.hasText(entity.getTargetType()) || !StringUtils.hasText(entity.getBeforeJson())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该审计记录不含可回滚的配置快照");
        }
        if (!Integer.valueOf(1).equals(entity.getStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "失败操作记录不可用于回滚");
        }

        // 若开启高危操作强制 2FA，则必须校验当前操作者已绑定启用 2FA 且动态码正确
        String reqRaw = sysConfigQueryApi.getString("admin_require_2fa_high_risk", "0");
        boolean require2fa = "1".equals(reqRaw) || "true".equalsIgnoreCase(reqRaw);
        if (require2fa) {
            Long operatorId = SecurityUtils.getCurrentUserId();
            SysUser operator = sysUserMapper.selectById(operatorId);
            if (operator == null
                    || !Integer.valueOf(1).equals(operator.getTotpEnabled())
                    || !StringUtils.hasText(operator.getTotpSecret())) {
                throw new BizException(ErrorCode.FORBIDDEN, "已开启高危回滚 2FA 强校验，请先在个人中心绑定并启用谷歌 2FA");
            }
            if (!StringUtils.hasText(req.getTotpCode())
                    || !TotpUtils.verifyCode(operator.getTotpSecret(), req.getTotpCode().trim())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "谷歌动态验证码错误或缺失");
            }
        }

        ConfigRollbackHandler handler = findHandler(entity.getTargetType());
        if (handler == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "暂不支持该配置类型的自动回滚: " + entity.getTargetType());
        }

        ConfigRollbackHandler.RollbackResult result = handler.rollback(entity.getTargetId(), entity.getBeforeJson());
        String sanitizedBefore = AuditSnapshotSanitizer.sanitizeJsonString(objectMapper, result.beforeJson());
        String sanitizedAfter = AuditSnapshotSanitizer.sanitizeJsonString(objectMapper, result.afterJson());

        AuditSnapshotContext.recordRollback(
                entity.getTargetType(),
                entity.getTargetId(),
                sanitizedBefore,
                sanitizedAfter,
                entity.getId()
        );

        return AuditLogRollbackRespVO.builder()
                .rollbackOfId(entity.getId())
                .targetType(entity.getTargetType())
                .targetId(entity.getTargetId())
                .preservedSecretFields(result.preservedSecretFields() == null ? List.of() : result.preservedSecretFields())
                .build();
    }

    public void exportCsv(SysAuditLogPageQuery query, HttpServletResponse response) throws IOException {
        String operatorName = StringUtils.hasText(query.getOperatorName()) ? query.getOperatorName().trim() : null;
        String module = StringUtils.hasText(query.getModule()) ? query.getModule().trim() : null;
        String targetType = StringUtils.hasText(query.getTargetType()) ? query.getTargetType().trim().toUpperCase(Locale.ROOT) : null;
        String targetId = StringUtils.hasText(query.getTargetId()) ? query.getTargetId().trim() : null;
        Integer status = query.getStatus();
        Boolean hasSnapshot = query.getHasSnapshot();
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));

        List<String> headers = List.of("ID", "操作人", "模块", "动作", "目标类型", "目标ID", "方法", "请求路径", "客户端IP", "状态", "错误信息", "耗时(ms)", "操作时间");
        CsvExportHelper.writeBatchedCsv(
                response,
                "audit_logs.csv",
                headers,
                pageNo -> {
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    return sysAuditLogMapper.selectList(
                            new LambdaQueryWrapper<SysAuditLog>()
                                    .like(operatorName != null, SysAuditLog::getOperatorName, operatorName)
                                    .eq(module != null, SysAuditLog::getModule, module)
                                    .eq(targetType != null, SysAuditLog::getTargetType, targetType)
                                    .eq(targetId != null, SysAuditLog::getTargetId, targetId)
                                    .eq(status != null, SysAuditLog::getStatus, status)
                                    .isNotNull(Boolean.TRUE.equals(hasSnapshot), SysAuditLog::getBeforeJson)
                                    .isNull(Boolean.FALSE.equals(hasSnapshot), SysAuditLog::getBeforeJson)
                                    .orderByDesc(SysAuditLog::getId)
                                    .last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset)
                    );
                },
                e -> List.of(
                        e.getId(),
                        safeString(e.getOperatorName()),
                        safeString(e.getModule()),
                        safeString(e.getAction()),
                        safeString(e.getTargetType()),
                        safeString(e.getTargetId()),
                        safeString(e.getRequestMethod()),
                        safeString(e.getRequestUri()),
                        safeString(e.getClientIp()),
                        Integer.valueOf(1).equals(e.getStatus()) ? "成功" : "失败",
                        safeString(e.getErrorMsg()),
                        e.getCostMs() == null ? 0L : e.getCostMs(),
                        CsvExportHelper.formatTime(e.getCreateTime(), siteZone)
                )
        );
    }

    private ConfigRollbackHandler findHandler(String targetType) {
        if (!StringUtils.hasText(targetType)) {
            return null;
        }
        String normalized = targetType.trim().toUpperCase(Locale.ROOT);
        for (ConfigRollbackHandler handler : rollbackHandlersProvider.orderedStream().toList()) {
            if (normalized.equalsIgnoreCase(handler.targetType())) {
                return handler;
            }
        }
        return null;
    }

    private List<AuditLogDiffVO.DiffFieldItem> computeDiffs(String beforeJson, String afterJson) {
        List<AuditLogDiffVO.DiffFieldItem> diffs = new ArrayList<>();
        try {
            JsonNode beforeNode = StringUtils.hasText(beforeJson) ? objectMapper.readTree(beforeJson) : objectMapper.createObjectNode();
            JsonNode afterNode = StringUtils.hasText(afterJson) ? objectMapper.readTree(afterJson) : objectMapper.createObjectNode();
            diffRecursive("", beforeNode, afterNode, diffs);
        } catch (Exception ignored) {
        }
        return diffs;
    }

    private void diffRecursive(String prefix, JsonNode before, JsonNode after, List<AuditLogDiffVO.DiffFieldItem> out) {
        if (Objects.equals(before, after)) {
            return;
        }
        if (before instanceof ObjectNode bObj && after instanceof ObjectNode aObj) {
            Set<String> allKeys = new TreeSet<>();
            bObj.fieldNames().forEachRemaining(allKeys::add);
            aObj.fieldNames().forEachRemaining(allKeys::add);
            for (String key : allKeys) {
                String path = StringUtils.hasText(prefix) ? prefix + "." + key : key;
                JsonNode bVal = bObj.get(key);
                JsonNode aVal = aObj.get(key);
                if (bVal == null || bVal.isMissingNode()) {
                    out.add(AuditLogDiffVO.DiffFieldItem.builder()
                            .field(path)
                            .beforeValue(null)
                            .afterValue(nodeToSimpleValue(aVal))
                            .changeType("ADDED")
                            .maskedSecret(AuditSnapshotSanitizer.isMaskedPlaceholder(aVal))
                            .build());
                } else if (aVal == null || aVal.isMissingNode()) {
                    out.add(AuditLogDiffVO.DiffFieldItem.builder()
                            .field(path)
                            .beforeValue(nodeToSimpleValue(bVal))
                            .afterValue(null)
                            .changeType("REMOVED")
                            .maskedSecret(AuditSnapshotSanitizer.isMaskedPlaceholder(bVal))
                            .build());
                } else if (bVal.isObject() && aVal.isObject()) {
                    diffRecursive(path, bVal, aVal, out);
                } else if (!Objects.equals(bVal, aVal)) {
                    out.add(AuditLogDiffVO.DiffFieldItem.builder()
                            .field(path)
                            .beforeValue(nodeToSimpleValue(bVal))
                            .afterValue(nodeToSimpleValue(aVal))
                            .changeType("MODIFIED")
                            .maskedSecret(AuditSnapshotSanitizer.isMaskedPlaceholder(bVal)
                                    || AuditSnapshotSanitizer.isMaskedPlaceholder(aVal))
                            .build());
                }
            }
            return;
        }
        out.add(AuditLogDiffVO.DiffFieldItem.builder()
                .field(StringUtils.hasText(prefix) ? prefix : "$")
                .beforeValue(nodeToSimpleValue(before))
                .afterValue(nodeToSimpleValue(after))
                .changeType("MODIFIED")
                .maskedSecret(AuditSnapshotSanitizer.isMaskedPlaceholder(before)
                        || AuditSnapshotSanitizer.isMaskedPlaceholder(after))
                .build());
    }

    private Object nodeToSimpleValue(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        return node.toString();
    }

    private SysAuditLogVO toVO(SysAuditLog entity) {
        SysAuditLogVO vo = new SysAuditLogVO();
        vo.setId(entity.getId());
        vo.setOperatorId(entity.getOperatorId());
        vo.setOperatorName(entity.getOperatorName());
        vo.setModule(entity.getModule());
        vo.setAction(entity.getAction());
        vo.setTargetType(entity.getTargetType());
        vo.setTargetId(entity.getTargetId());
        vo.setHasSnapshot(StringUtils.hasText(entity.getBeforeJson()));
        vo.setRollbackOfId(entity.getRollbackOfId());
        vo.setRequestMethod(entity.getRequestMethod());
        vo.setRequestUri(entity.getRequestUri());
        vo.setRequestParams(entity.getRequestParams());
        vo.setClientIp(entity.getClientIp());
        vo.setStatus(entity.getStatus());
        vo.setErrorMsg(entity.getErrorMsg());
        vo.setCostMs(entity.getCostMs());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    private String safeString(String value) {
        return value != null ? value : "";
    }
}
