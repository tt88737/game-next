package com.gamenext.activity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class NewUserApplyReq {

    @NotNull(message = "礼包档位不能为空")
    private Integer gearNo;
}
