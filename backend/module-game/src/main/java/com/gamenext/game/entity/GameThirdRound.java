package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_third_round")
public class GameThirdRound {

    public static final int STATUS_IN_PROGRESS = 0;
    public static final int STATUS_SETTLED = 1;
    public static final int STATUS_CANCELLED = 2;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String roundOrderNo;
    private Long userId;
    private String gameCode;
    private String providerCode;
    private BigDecimal betAmount;
    private BigDecimal winAmount;
    private String outcome;
    private Integer status;
    private String externalRoundId;
    private String externalTxId;
    private String sessionId;
    private BigDecimal validBetAmount;
    private String currency;
    private LocalDateTime settleTime;
    private String rawPayload;
    private LocalDateTime createTime;
}
