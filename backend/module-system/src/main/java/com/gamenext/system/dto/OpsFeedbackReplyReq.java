package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class OpsFeedbackReplyReq {

    @NotBlank(message = "回复内容不能为空")
    private String replyContent;
}
