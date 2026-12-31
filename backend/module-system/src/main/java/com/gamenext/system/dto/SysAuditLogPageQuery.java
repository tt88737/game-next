package com.gamenext.system.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SysAuditLogPageQuery extends PageQuery {

    private String operatorName;
    private String module;
    private Integer status;
    private String targetType;
    private String targetId;
    private Boolean hasSnapshot;
}
