package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("finance_gateway_notify_log")
public class FinanceGatewayNotifyLog {

    public static final int VERIFY_PENDING = 0;
    public static final int VERIFY_PASS = 1;
    public static final int VERIFY_FAIL = 2;
    public static final int VERIFY_DUPLICATE = 3;
    public static final int VERIFY_AMOUNT_MISMATCH = 4;

    public static final int PROCESS_PENDING = 0;
    public static final int PROCESS_SUCCESS = 1;
    public static final int PROCESS_FAIL = 2;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String notifyId;
    private String bizType;
    private String channelCode;
    private String orderNo;
    private String thirdPartyOrderNo;
    private String clientIp;
    private String requestHeaders;
    private String requestBody;
    private Integer verifyStatus;
    private Integer processStatus;
    private String errorMsg;
    private String responseBody;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
