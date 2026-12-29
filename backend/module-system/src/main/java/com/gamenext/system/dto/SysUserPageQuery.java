package com.gamenext.system.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SysUserPageQuery extends PageQuery {

    private String username;
    private String account;
    private String keyword;
    private Integer status;
}
