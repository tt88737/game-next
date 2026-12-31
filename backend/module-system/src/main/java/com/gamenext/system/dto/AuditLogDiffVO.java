package com.gamenext.system.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogDiffVO {

    private Long id;
    private String targetType;
    private String targetId;
    private String action;
    private String operatorName;
    private LocalDateTime createTime;
    private Long rollbackOfId;
    private Boolean canRollback;
    private String beforeJson;
    private String afterJson;
    private List<DiffFieldItem> diffs;
    private List<String> preservedSecretKeys;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DiffFieldItem {
        private String field;
        private Object beforeValue;
        private Object afterValue;
        private String changeType; // ADDED / REMOVED / MODIFIED
        private Boolean maskedSecret;
    }
}
