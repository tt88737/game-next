package com.gamenext.common.audit;

/**
 * 基于 ThreadLocal 的高危配置变更审计快照上下文。
 * 业务 Service 在修改配置前后写入 before/after 快照，由 AuditLogAspect 在 finally 读取并清理。
 */
public final class AuditSnapshotContext {

    private static final ThreadLocal<SnapshotHolder> HOLDER = new ThreadLocal<>();

    private AuditSnapshotContext() {
    }

    public static void record(String targetType, String targetId, String beforeJson, String afterJson) {
        HOLDER.set(new SnapshotHolder(targetType, targetId, beforeJson, afterJson, null));
    }

    public static void recordRollback(String targetType, String targetId, String beforeJson, String afterJson, Long rollbackOfId) {
        HOLDER.set(new SnapshotHolder(targetType, targetId, beforeJson, afterJson, rollbackOfId));
    }

    public static void setRollbackOfId(Long rollbackOfId) {
        SnapshotHolder current = HOLDER.get();
        if (current == null) {
            HOLDER.set(new SnapshotHolder(null, null, null, null, rollbackOfId));
        } else {
            HOLDER.set(new SnapshotHolder(
                    current.targetType(),
                    current.targetId(),
                    current.beforeJson(),
                    current.afterJson(),
                    rollbackOfId
            ));
        }
    }

    public static SnapshotHolder consume() {
        SnapshotHolder holder = HOLDER.get();
        HOLDER.remove();
        return holder;
    }

    public static void clear() {
        HOLDER.remove();
    }

    public record SnapshotHolder(
            String targetType,
            String targetId,
            String beforeJson,
            String afterJson,
            Long rollbackOfId
    ) {
    }
}
