package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class GameCategoryVO {

    private Long id;
    private String categoryCode;
    private String categoryName;
    private String iconUrl;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
