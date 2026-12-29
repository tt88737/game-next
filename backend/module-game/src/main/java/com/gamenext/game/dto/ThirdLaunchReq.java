package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ThirdLaunchReq {

    @NotBlank(message = "游戏编码不能为空")
    private String gameCode;

    /**
     * REAL / DEMO，默认 REAL
     */
    private String mode;

    /**
     * H5 / PC，默认 H5
     */
    private String device;

    /**
     * 退出游戏后的返回地址
     */
    private String returnUrl;
}
