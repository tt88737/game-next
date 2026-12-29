package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SysConfigCreateReq {

    @NotBlank(message = "参数键不能为空")
    @Size(max = 100, message = "参数键长度不能超过 100")
    private String configKey;

    @NotBlank(message = "参数名称不能为空")
    @Size(max = 100, message = "参数名称长度不能超过 100")
    private String configName;

    @NotBlank(message = "参数值不能为空")
    @Size(max = 500, message = "参数值长度不能超过 500")
    private String configValue;

    @Size(max = 50, message = "参数分组长度不能超过 50")
    private String configGroup = "general";

    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark = "";
}
