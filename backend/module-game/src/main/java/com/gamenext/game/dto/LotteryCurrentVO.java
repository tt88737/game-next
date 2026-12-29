package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class LotteryCurrentVO {

    private Long issueId;
    private String gameKind;
    private String roomCode;
    private String issueNo;
    private Integer status;
    private boolean closed;
    private long countdownSeconds;
    private long closeCountdownSeconds;
    private LocalDateTime openTime;
    private LocalDateTime closeTime;
    private LocalDateTime drawTime;
    private List<LotteryIssueVO> history;
}
