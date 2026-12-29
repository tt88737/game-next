package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_lottery_win_rate_config")
public class GameLotteryWinRateConfig {

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    public static final String MODE_RANDOM = "RANDOM";
    public static final String MODE_KILL_PROFIT = "KILL_PROFIT";
    public static final String MODE_TARGET_RATE = "TARGET_RATE";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String gameKind;
    private String controlMode;
    private BigDecimal targetKillRate;
    private BigDecimal minPoolBet;
    private Integer status;
    private LocalDateTime updateTime;
}
