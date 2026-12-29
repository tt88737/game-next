package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_game_favorite")
public class MemberGameFavorite {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String gameCode;
    private LocalDateTime createdAt;
}
