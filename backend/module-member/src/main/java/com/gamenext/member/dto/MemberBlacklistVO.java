package com.gamenext.member.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MemberBlacklistVO {

    private Long id;
    private Long userId;
    private String username;
    private String blockType;
    private String reason;
    private Integer status;
    private LocalDateTime createdAt;
}
