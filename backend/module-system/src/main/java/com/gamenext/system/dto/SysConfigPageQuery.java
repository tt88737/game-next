package com.gamenext.system.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SysConfigPageQuery extends PageQuery {

    private String keyword;
    private String configGroup;
}
