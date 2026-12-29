package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("game_third_blacklist")
public class GameThirdBlacklist {

    public static final String PROVIDER_ALL = "ALL";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String providerCode;
    private String reason;
    private String operatorName;
    private LocalDateTime createTime;
}
