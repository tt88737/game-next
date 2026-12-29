package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_third_tx")
public class GameThirdTx {

    public static final int STATUS_SUCCESS = 1;
    public static final int STATUS_FAILED = 2;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String providerCode;
    private String externalTxId;
    private String roundOrderNo;
    private String externalRoundId;
    private Long userId;
    private String gameCode;
    private String action;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private Integer status;
    private String requestPayload;
    private String responsePayload;
    private LocalDateTime createTime;
}
