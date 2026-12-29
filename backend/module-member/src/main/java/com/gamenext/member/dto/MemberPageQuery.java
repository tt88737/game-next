package com.gamenext.member.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class MemberPageQuery extends PageQuery {

    private Long userId;
    private String keyword;
    private String account;
    private Integer status;
    private Integer isTest;
    private Long groupId;
}
