package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsBannerSaveReq {

    private Long id;

    @NotBlank(message = "Banner标题不能为空")
    @Size(max = 100, message = "Banner标题长度不能超过100")
    private String title;

    @NotBlank(message = "图片地址不能为空")
    @Size(max = 500, message = "图片地址长度不能超过500")
    private String imageUrl;

    @Size(max = 255, message = "跳转链接长度不能超过255")
    private String linkUrl;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    @NotNull(message = "状态不能为空")
    private Integer status;
}
