package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SysIpWhitelistVO {

    private Long id;
    private String ipAddress;
    private String remark;
    private Integer status;
    private LocalDateTime createdAt;
}
