package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SameIpSummaryVO {

    private String loginIp;
    private int accountCount;
    private List<String> usernames;
    private LocalDateTime lastLoginTime;
}
