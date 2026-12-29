package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OpsHelpArticleVO {

    private Long id;
    private String category;
    private String title;
    private String content;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
