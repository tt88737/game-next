package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AdminPullOrdersReq {

    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
