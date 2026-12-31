package com.gamenext.common.audit;

/**
 * 可由 AuditLogAspect 在审计记录落库后自动回填新生成审计日志 ID 的响应体契约。
 */
public interface AuditRollbackIdReceiver {

    void setNewAuditLogId(Long newAuditLogId);
}
