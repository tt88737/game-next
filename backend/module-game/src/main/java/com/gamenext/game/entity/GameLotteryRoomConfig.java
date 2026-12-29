package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("game_lottery_room_config")
public class GameLotteryRoomConfig {

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String gameKind;
    private String roomCode;
    private String roomName;
    private Integer intervalSeconds;
    private Integer closeBeforeSeconds;
    private Integer status;
    private Integer sortOrder;
    private LocalDateTime updateTime;
}
