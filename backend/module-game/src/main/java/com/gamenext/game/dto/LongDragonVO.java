package com.gamenext.game.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LongDragonVO {

    private String gameCode;
    private String gameName;
    private String roomCode;
    private String playType;
    private String betOption;
    private Integer streakCount;
    private String latestIssueNo;
    private BigDecimal odds;
}
