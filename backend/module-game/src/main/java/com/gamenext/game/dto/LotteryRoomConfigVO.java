package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LotteryRoomConfigVO {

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
