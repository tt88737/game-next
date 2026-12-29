package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SameDeviceSummaryVO {

    private String deviceFp;
    private int accountCount;
    private List<Long> userIds;
    private List<String> accounts;
    private LocalDateTime lastLoginTime;
}
