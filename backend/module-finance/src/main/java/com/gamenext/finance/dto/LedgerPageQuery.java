package com.gamenext.finance.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class LedgerPageQuery extends PageQuery {

    private Long userId;
    private String bizType;
    private String bizOrderNo;
}
