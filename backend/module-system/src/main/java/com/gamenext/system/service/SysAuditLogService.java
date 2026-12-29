package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.audit.AuditLogRecord;
import com.gamenext.common.audit.AuditLogWriterApi;
import com.gamenext.common.result.PageResult;
import com.gamenext.system.dto.SysAuditLogPageQuery;
import com.gamenext.system.dto.SysAuditLogVO;
import com.gamenext.system.entity.SysAuditLog;
import com.gamenext.system.mapper.SysAuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysAuditLogService implements AuditLogWriterApi {

    private final SysAuditLogMapper sysAuditLogMapper;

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
