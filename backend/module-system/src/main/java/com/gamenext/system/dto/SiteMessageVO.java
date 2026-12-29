package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SiteMessageVO {

    private Long id;
    private Long userId;
    private String account;
    private String title;
    private String content;
    private Integer isRead;
    private LocalDateTime createTime;
}
