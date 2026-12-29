package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_lottery_bet")
public class GameLotteryBet {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_WIN = 1;
    public static final int STATUS_LOSE = 2;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private String gameKind;
    private String roomCode;
    private String issueNo;
    private String playCode;
    private String betContent;
    private BigDecimal betAmount;
    private BigDecimal feeAmount;
    private BigDecimal realBetAmount;
    private BigDecimal odds;
    private BigDecimal winAmount;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime settleTime;
}
