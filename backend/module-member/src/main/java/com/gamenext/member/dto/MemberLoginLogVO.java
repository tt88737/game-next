package com.gamenext.member.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MemberLoginLogVO {

    private Long id;
    private Long userId;
    private String username;
    private String loginIp;
    private String deviceFp;
    private String userAgent;
    private String loginStatus;
    private LocalDateTime createdAt;
}
