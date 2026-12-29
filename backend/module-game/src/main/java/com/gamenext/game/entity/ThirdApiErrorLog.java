package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("third_api_error_log")
public class ThirdApiErrorLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String providerCode;
    private String apiAction;
    private String direction;
    private String requestUrl;
    private String traceId;
    private Long userId;
    private String roundOrderNo;
    private Integer httpStatus;
    private String errorCode;
    private String errorMsg;
    private String requestBody;
    private String responseBody;
    private Long latencyMs;
    private Integer alertStatus;
    private LocalDateTime createTime;
}
