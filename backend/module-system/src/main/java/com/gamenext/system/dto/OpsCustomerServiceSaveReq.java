package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class OpsCustomerServiceSaveReq {

    private Long id;

    @NotBlank(message = "客服分组名称不能为空")
    private String groupName;

    @NotBlank(message = "客服名称不能为空")
    private String serviceName;

    @NotBlank(message = "渠道类型不能为空")
    private String channelType;

    @NotBlank(message = "联系外链不能为空")
    private String contactUrl;

    private Integer sortOrder = 1;

    private Integer status = 1;
}
