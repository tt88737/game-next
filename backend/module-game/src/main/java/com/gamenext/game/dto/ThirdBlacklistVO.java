package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ThirdBlacklistVO {

    private Long id;
    private Long userId;
    private String username;
    private String account;
    private String providerCode;
    private String reason;
    private String operatorName;
    private LocalDateTime createTime;
}
