package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SysConfigVO {

    private Long id;
    private String configKey;
    private String configName;
    private String configValue;
    private String configGroup;
    private String remark;
    private LocalDateTime updateTime;
}
