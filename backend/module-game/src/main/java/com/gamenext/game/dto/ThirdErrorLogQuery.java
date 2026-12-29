package com.gamenext.game.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ThirdErrorLogQuery extends PageQuery {

    private String providerCode;
    private String direction;
    private String apiAction;
    private String traceId;
    private String roundOrderNo;
    private Long userId;
}
