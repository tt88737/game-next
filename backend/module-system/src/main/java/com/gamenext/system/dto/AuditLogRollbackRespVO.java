package com.gamenext.system.dto;

import com.gamenext.common.audit.AuditRollbackIdReceiver;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogRollbackRespVO implements AuditRollbackIdReceiver {

    private Long newAuditLogId;
    private Long rollbackOfId;
    private String targetType;
    private String targetId;
    private List<String> preservedSecretFields;
}
