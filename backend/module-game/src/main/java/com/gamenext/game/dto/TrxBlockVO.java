package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TrxBlockVO {

    private Long id;
    private String roomCode;
    private String issueNo;
    private Integer status;
    private String drawResult;
    private LocalDateTime drawTime;
    private Long blockHeight;
    private String blockHash;
    private Boolean simulated;
}
