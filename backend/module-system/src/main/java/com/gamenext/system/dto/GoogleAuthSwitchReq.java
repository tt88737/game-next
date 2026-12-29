package com.gamenext.system.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GoogleAuthSwitchReq {

    @NotNull(message = "开关状态不能为空")
    private Boolean enabled;
}
