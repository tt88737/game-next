package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class LegalConsentReq {

    @NotBlank(message = "协议类型不能为空")
    private String docType;

    @NotBlank(message = "协议版本号不能为空")
    @Pattern(regexp = "^[0-9]+(\\.[0-9]+){1,2}$", message = "版本号格式非法")
    private String version;
}
