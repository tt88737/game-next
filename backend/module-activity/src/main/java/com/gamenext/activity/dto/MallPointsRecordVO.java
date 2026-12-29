package com.gamenext.activity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MallPointsRecordVO {

    private Long id;
    private Long changePoints;
    private Long afterPoints;
    private String bizType;
    private String remark;
    private LocalDateTime createdAt;
}
