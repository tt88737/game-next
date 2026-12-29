package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("game_third_pull_cursor")
public class GameThirdPullCursor {

    public static final int STATUS_ERROR = 0;
    public static final int STATUS_OK = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String providerCode;
    private LocalDateTime lastPullTime;
    private String lastCursor;
    private Integer status;
    private String lastError;
    private LocalDateTime updateTime;
}
