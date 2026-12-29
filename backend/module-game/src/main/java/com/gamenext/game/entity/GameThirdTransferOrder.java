package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_third_transfer_order")
public class GameThirdTransferOrder {

    public static final String DIR_IN = "IN";
    public static final String DIR_OUT = "OUT";

    public static final int STATUS_PROCESSING = 0;
    public static final int STATUS_SUCCESS = 1;
    public static final int STATUS_FAILED = 2;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private String providerCode;
    private String direction;
    private BigDecimal amount;
    private Integer status;
    private String externalTxId;
    private String errorMsg;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
