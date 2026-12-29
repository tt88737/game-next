package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSubordinateVO {

    private Long userId;
    private String account;
    private String nickname;
    private Integer level;
    private Integer vipLevel;
    private Integer status;
    private LocalDateTime createTime;
}
