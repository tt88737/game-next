package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminCategorySaveReq {

    @NotBlank(message = "大类编码不能为空")
    private String categoryCode;

    @NotBlank(message = "大类名称不能为空")
    private String categoryName;

    private String iconUrl;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    @NotNull(message = "状态不能为空")
    private Integer status;
}
