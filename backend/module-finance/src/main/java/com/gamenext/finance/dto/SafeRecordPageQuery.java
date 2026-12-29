package com.gamenext.finance.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SafeRecordPageQuery extends PageQuery {

    private Long userId;
    private String memberAccount;
    private String bizNo;
    private String recordType;
}
