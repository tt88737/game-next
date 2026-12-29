package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SysAreaCodeSaveReq {

    private Long id;

    @NotBlank(message = "国家/地区名称不能为空")
    @Size(max = 64, message = "国家/地区名称长度不能超过64")
    private String countryName;

    @NotBlank(message = "国际区号不能为空")
    @Size(max = 16, message = "国际区号长度不能超过16")
    private String dialCode;

    @NotBlank(message = "语言编码不能为空")
    @Size(max = 16, message = "语言编码长度不能超过16")
    private String langCode;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    @NotNull(message = "状态不能为空")
    private Integer status;
}
