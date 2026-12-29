package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class NotifyChannelTestReq {

    @NotBlank(message = "通道类型不能为空")
    @Size(max = 20, message = "通道类型长度不能超过 20")
    private String channelType;

    @NotBlank(message = "接收目标不能为空")
    @Size(max = 120, message = "接收目标长度不能超过 120")
    private String target;

    @NotBlank(message = "发送内容不能为空")
    private String content;
}
