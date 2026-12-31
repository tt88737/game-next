package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LegalDocumentSaveReq {

    @NotBlank(message = "协议类型不能为空")
    private String docType;

    @NotBlank(message = "语种不能为空")
    private String locale;

    @NotBlank(message = "版本号不能为空")
    @Pattern(regexp = "^[0-9]+(\\.[0-9]+){1,2}$", message = "版本号格式须为 x.y 或 x.y.z")
    private String version;

    @NotBlank(message = "协议标题不能为空")
    @Size(max = 160, message = "协议标题不能超过 160 字符")
    private String title;

    @NotBlank(message = "协议正文不能为空")
    private String contentMd;

    private Boolean requireReconsent;

    private Boolean published;
}
