package com.gamenext.member.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AdminRebateRecordQuery extends PageQuery {

    private String beneficiaryAccount;
    private String fromAccount;
    private String orderNo;
    private Integer distance;
}
