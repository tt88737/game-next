package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 推广海报公开展示 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SharePosterDTO {

    private Long id;
    private String title;
    private String imageUrl;
    private String subtitle;
    private Integer sortOrder;
}
