package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ChampionshipVO {

    private Long id;
    private String title;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private BigDecimal prizePool;
    private Integer status;
    private String rewardTiersJson;
    private Integer fillVirtualBots;
    private LocalDateTime createTime;
}
