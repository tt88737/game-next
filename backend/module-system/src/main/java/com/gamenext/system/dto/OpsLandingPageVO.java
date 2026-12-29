package com.gamenext.system.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class OpsLandingPageVO {

    private Long id;

    private String pageCode;

    private String pageName;

    private String templateType;

    private String channelCode;

    private String title;

    private String subtitle;

    private String appIconUrl;

    private BigDecimal ratingScore;

    private String downloadText;

    private String developerName;

    private String screenshotsJson;

    private String reviewsJson;

    private String ctaText;

    private String targetUrl;

    private String sharePath;

    private Long pvCount;

    private Long clickCount;

    private BigDecimal ctrPercent;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
