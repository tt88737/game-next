package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.audit.AuditLogRecord;
import com.gamenext.common.audit.AuditLogWriterApi;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.system.dto.SysAuditLogPageQuery;
import com.gamenext.system.dto.SysAuditLogVO;
import com.gamenext.system.entity.SysAuditLog;
import com.gamenext.system.mapper.SysAuditLogMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysAuditLogService implements AuditLogWriterApi {

    private final SysAuditLogMapper sysAuditLogMapper;
    private final SysConfigQueryApi sysConfigQueryApi;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void write(AuditLogRecord record) {
        if (record == null) {
            return;
        }
        SysAuditLog entity = new SysAuditLog();
        entity.setOperatorId(record.getOperatorId());
        entity.setOperatorName(safeString(record.getOperatorName()));
        entity.setModule(safeString(record.getModule()));
        entity.setAction(safeString(record.getAction()));
        entity.setTargetId(safeString(record.getTargetId()));
        entity.setRequestMethod(safeString(record.getRequestMethod()));
        entity.setRequestUri(safeString(record.getRequestUri()));
        entity.setRequestParams(record.getRequestParams());
        entity.setClientIp(safeString(record.getClientIp()));
        entity.setStatus(record.getStatus() != null ? record.getStatus() : 1);
        entity.setErrorMsg(safeString(record.getErrorMsg()));
        entity.setCostMs(record.getCostMs() != null ? record.getCostMs() : 0L);
        entity.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysAuditLogMapper.insert(entity);
    }

    public PageResult<SysAuditLogVO> pageAuditLogs(SysAuditLogPageQuery query) {
        String operatorName = StringUtils.hasText(query.getOperatorName()) ? query.getOperatorName().trim() : null;
        String module = StringUtils.hasText(query.getModule()) ? query.getModule().trim() : null;
        Integer status = query.getStatus();

        LambdaQueryWrapper<SysAuditLog> wrapper = new LambdaQueryWrapper<SysAuditLog>()
                .like(operatorName != null, SysAuditLog::getOperatorName, operatorName)
                .eq(module != null, SysAuditLog::getModule, module)
                .eq(status != null, SysAuditLog::getStatus, status)
                .orderByDesc(SysAuditLog::getId);

        Page<SysAuditLog> page = sysAuditLogMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<SysAuditLogVO> vos = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public void exportCsv(SysAuditLogPageQuery query, HttpServletResponse response) throws IOException {
        String operatorName = StringUtils.hasText(query.getOperatorName()) ? query.getOperatorName().trim() : null;
        String module = StringUtils.hasText(query.getModule()) ? query.getModule().trim() : null;
        Integer status = query.getStatus();
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));

        List<String> headers = List.of("ID", "操作人", "模块", "动作", "目标ID", "方法", "请求路径", "客户端IP", "状态", "错误信息", "耗时(ms)", "操作时间");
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
                                    .eq(status != null, SysAuditLog::getStatus, status)
                                    .orderByDesc(SysAuditLog::getId)
                                    .last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset)
                    );
                },
                e -> List.of(
                        e.getId(),
                        safeString(e.getOperatorName()),
                        safeString(e.getModule()),
                        safeString(e.getAction()),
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

    private SysAuditLogVO toVO(SysAuditLog entity) {
        SysAuditLogVO vo = new SysAuditLogVO();
        vo.setId(entity.getId());
        vo.setOperatorId(entity.getOperatorId());
        vo.setOperatorName(entity.getOperatorName());
        vo.setModule(entity.getModule());
        vo.setAction(entity.getAction());
        vo.setTargetId(entity.getTargetId());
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
