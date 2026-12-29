package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OpsSharePosterVO {

    private Long id;
    private String title;
    private String imageUrl;
    private String subtitle;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
