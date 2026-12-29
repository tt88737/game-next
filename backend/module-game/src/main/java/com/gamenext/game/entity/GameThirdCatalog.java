package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("game_third_catalog")
public class GameThirdCatalog {

    public static final int STATUS_MAINTENANCE = 0;
    public static final int STATUS_NORMAL = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String gameCode;
    private String providerCode;
    private String categoryCode;
    private String gameName;
    private String coverUrl;
    private Integer status;
    private Integer sortOrder;
    private String externalGameId;
    private Integer supportDemo;
    private String deviceType;
}
