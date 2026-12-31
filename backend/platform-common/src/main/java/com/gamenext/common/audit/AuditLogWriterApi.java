package com.gamenext.common.audit;

/**
 * 审计日志持久化接口，由 module-system 实现，保持 platform-common 不依赖业务模块。
 */
public interface AuditLogWriterApi {

    void write(AuditLogRecord record);

    default Long writeAndReturnId(AuditLogRecord record) {
        write(record);
        return null;
    }
}
