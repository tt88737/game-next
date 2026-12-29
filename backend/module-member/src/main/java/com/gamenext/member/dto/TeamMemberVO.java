package com.gamenext.member.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TeamMemberVO {

    private Long userId;
    private String account;
    private String nickname;
    private Integer distance;
    private Integer vipLevel;
    private LocalDateTime createTime;
}
