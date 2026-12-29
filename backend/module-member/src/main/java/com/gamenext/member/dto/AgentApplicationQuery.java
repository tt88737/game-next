package com.gamenext.member.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AgentApplicationQuery extends PageQuery {

    private String status;
    private String account;
}
