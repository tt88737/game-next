package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_lottery_play_config")
public class GameLotteryPlayConfig {

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String gameKind;
    private String playCode;
    private String playName;
    private String betOption;
    private BigDecimal odds;
    private BigDecimal minBet;
    private BigDecimal maxBet;
    private BigDecimal periodMaxBet;
    private Integer status;
    private Integer sortOrder;
    private LocalDateTime updateTime;
}
