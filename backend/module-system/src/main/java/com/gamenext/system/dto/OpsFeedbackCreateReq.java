package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsFeedbackCreateReq {

    @NotBlank(message = "反馈标题不能为空")
    @Size(max = 128, message = "反馈标题长度不能超过128")
    private String title;

    @NotBlank(message = "反馈内容不能为空")
    private String content;
}
