package com.gamenext.member.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProfitRebateQuery extends PageQuery {

    private String periodKey;
    private Long agentUserId;
}
