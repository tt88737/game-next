package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class NotifyChannelSaveReq {

    private Long id;

    @NotBlank(message = "通道类型不能为空")
    @Size(max = 20, message = "通道类型长度不能超过 20")
    private String channelType;

    @NotBlank(message = "通道名称不能为空")
    @Size(max = 64, message = "通道名称长度不能超过 64")
    private String channelName;

    @NotBlank(message = "端点配置不能为空")
    private String endpointConfig;

    private Integer status;
}
