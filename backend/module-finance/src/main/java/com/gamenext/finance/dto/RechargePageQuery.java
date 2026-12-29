package com.gamenext.finance.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RechargePageQuery extends PageQuery {

    private Long userId;
    private String account;
    private String keyword;
    private String orderNo;
    private Integer status;
}
