package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsSitePartnerSaveReq {

    private Long id;

    @NotBlank(message = "合作伙伴名称不能为空")
    @Size(max = 64, message = "合作伙伴名称长度不能超过 64")
    private String name;

    @Size(max = 255, message = "Logo URL 长度不能超过 255")
    private String logoUrl;

    @Size(max = 255, message = "跳转链接长度不能超过 255")
    private String linkUrl;

    private Integer sortOrder;

    private Integer status;
}
