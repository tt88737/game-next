package com.gamenext.system.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class OpsLandingPageSaveReq {

    private Long id;

    @NotBlank(message = "落地页编码不能为空")
    @Size(max = 64, message = "落地页编码长度不能超过 64")
    private String pageCode;

    @NotBlank(message = "落地页名称不能为空")
    @Size(max = 64, message = "落地页名称长度不能超过 64")
    private String pageName;

    @Size(max = 32, message = "模板类型长度不能超过 32")
    private String templateType;

    @Size(max = 64, message = "渠道编码长度不能超过 64")
    private String channelCode;

    @NotBlank(message = "主标题不能为空")
    @Size(max = 128, message = "主标题长度不能超过 128")
    private String title;

    @Size(max = 255, message = "副标题长度不能超过 255")
    private String subtitle;

    @Size(max = 255, message = "应用图标URL长度不能超过 255")
    private String appIconUrl;

    @DecimalMin(value = "0.0", message = "评分不能小于 0")
    @DecimalMax(value = "5.0", message = "评分不能大于 5")
    private BigDecimal ratingScore;

    @Size(max = 64, message = "下载量文案长度不能超过 64")
    private String downloadText;

    @Size(max = 64, message = "开发者名称长度不能超过 64")
    private String developerName;

    @Size(max = 2048, message = "截图JSON长度不能超过 2048")
    private String screenshotsJson;

    @Size(max = 2048, message = "评论JSON长度不能超过 2048")
    private String reviewsJson;

    @Size(max = 64, message = "按钮文案长度不能超过 64")
    private String ctaText;

    @Size(max = 255, message = "跳转目标地址长度不能超过 255")
    private String targetUrl;

    private Integer status;
}
