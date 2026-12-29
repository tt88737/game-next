package com.gamenext.activity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class NewUserClaimReq {

    private Long id;

    @NotNull(message = "礼包档位不能为空")
    private Integer gearNo;
}
