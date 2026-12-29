package com.gamenext.member.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class VipLogVO {

    private Long id;
    private Long userId;
    private String memberAccount;
    private String sourceType;
    private String sourceOrderNo;
    private Long expDelta;
    private Long expAfter;
    private Integer levelBefore;
    private Integer levelAfter;
    private LocalDateTime createTime;
}
