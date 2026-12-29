package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ThirdFavoriteReq {

    @NotBlank(message = "游戏编码不能为空")
    private String gameCode;
}
