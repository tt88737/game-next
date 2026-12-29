package com.gamenext.finance.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class NotifyLogPageQuery extends PageQuery {
    private String bizType;
    private String channelCode;
    private String orderNo;
    private String thirdPartyOrderNo;
    private Integer verifyStatus;
    private Integer processStatus;
}
