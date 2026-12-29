package com.gamenext.system.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class WorkOrderConfigSaveReq {

    private Long id;

    @NotBlank(message = "分类编码不能为空")
    private String categoryCode;

    @NotBlank(message = "分类名称不能为空")
    private String categoryName;

    @Min(value = 1, message = "SLA 时限至少为 1 分钟")
    private Integer slaMinutes;

    private String autoReply;
    private Integer sortOrder;
    private Integer status;
}
