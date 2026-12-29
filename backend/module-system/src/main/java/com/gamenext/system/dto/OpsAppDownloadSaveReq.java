package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsAppDownloadSaveReq {

    private Long id;

    @Size(max = 64, message = "渠道编码长度不能超过 64")
    private String channelCode;

    @Size(max = 16, message = "平台类型长度不能超过 16")
    private String platform;

    @Size(max = 32, message = "版本号长度不能超过 32")
    private String versionName;

    @NotBlank(message = "下载地址不能为空")
    @Size(max = 512, message = "下载地址长度不能超过 512")
    private String downloadUrl;

    private Integer forceUpdate;

    @Size(max = 512, message = "更新说明长度不能超过 512")
    private String releaseNotes;

    private Integer status;
}
