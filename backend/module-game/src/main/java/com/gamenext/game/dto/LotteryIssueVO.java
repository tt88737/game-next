package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LotteryIssueVO {

    private Long id;
    private String gameKind;
    private String roomCode;
    private String issueNo;
    private Integer status;
    private String presetResult;
    private String drawResult;
    private String drawDetailJson;
    private Long blockHeight;
    private String blockHash;
    private LocalDateTime openTime;
    private LocalDateTime closeTime;
    private LocalDateTime drawTime;
}
