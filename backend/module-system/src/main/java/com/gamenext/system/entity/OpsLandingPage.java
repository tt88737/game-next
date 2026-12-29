package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("ops_landing_page")
public class OpsLandingPage {

    @TableId(type = IdType.AUTO)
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

    private Long pvCount;

    private Long clickCount;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
