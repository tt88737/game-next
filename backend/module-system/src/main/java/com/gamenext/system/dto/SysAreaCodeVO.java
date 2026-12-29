package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SysAreaCodeVO {

    private Long id;
    private String countryName;
    private String dialCode;
    private String langCode;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
