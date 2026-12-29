package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("game_lottery_issue")
public class GameLotteryIssue {

    public static final int STATUS_OPEN = 0;
    public static final int STATUS_CLOSED = 1;
    public static final int STATUS_DRAWN = 2;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String gameKind;
    private String roomCode;
    private String issueNo;
    private Integer status;
    private String presetResult;
    private String drawResult;
    private String drawDetailJson;
    private LocalDateTime openTime;
    private LocalDateTime closeTime;
    private LocalDateTime drawTime;
}
