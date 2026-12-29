package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OpsBannerVO {

    private Long id;
    private String title;
    private String imageUrl;
    private String linkUrl;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime updateTime;
}
