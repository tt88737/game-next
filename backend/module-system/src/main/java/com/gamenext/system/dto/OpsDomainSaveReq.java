package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsDomainSaveReq {

    private Long id;

    @NotBlank(message = "域名地址不能为空")
    @Size(max = 255, message = "域名地址长度不能超过 255")
    private String domainUrl;

    @Size(max = 32, message = "域名类型长度不能超过 32")
    private String domainType;

    @Size(max = 64, message = "渠道编码长度不能超过 64")
    private String channelCode;

    @Size(max = 20, message = "状态长度不能超过 20")
    private String status;

    private Integer isPrimary;

    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark;
}
