package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SysIpWhitelistSaveReq {

    private Long id;

    @NotBlank(message = "IP地址不能为空")
    @Size(max = 64, message = "IP地址长度不能超过64")
    private String ipAddress;

    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;

    private Integer status;
}
