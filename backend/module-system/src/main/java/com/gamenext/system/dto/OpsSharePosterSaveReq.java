package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsSharePosterSaveReq {

    private Long id;

    @NotBlank(message = "海报标题不能为空")
    @Size(max = 100, message = "海报标题长度不能超过100")
    private String title;

    @NotBlank(message = "海报图片地址不能为空")
    @Size(max = 500, message = "海报图片地址长度不能超过500")
    private String imageUrl;

    @Size(max = 200, message = "副标题长度不能超过200")
    private String subtitle;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    @NotNull(message = "状态不能为空")
    private Integer status;
}
