package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class WorkOrderCreateReq {

    @NotBlank(message = "工单分类不能为空")
    private String category;

    private String categoryCode;

    @NotBlank(message = "工单内容不能为空")
    private String content;
}
