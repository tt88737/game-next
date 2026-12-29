package com.gamenext.activity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MallScoreLedgerVO {

    private Long id;
    private Long userId;
    private String bizType;
    private String bizNo;
    private Long delta;
    private Long scoreAfter;
    private String remark;
    private LocalDateTime createTime;
}
