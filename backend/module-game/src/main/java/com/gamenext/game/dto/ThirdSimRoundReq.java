package com.gamenext.game.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ThirdSimRoundReq {

    @NotBlank(message = "局内单号不能为空")
    private String roundOrderNo;

    @NotBlank(message = "游戏编码不能为空")
    private String gameCode;

    @NotNull(message = "下注金额不能为空")
    @DecimalMin(value = "0.01", message = "下注金额最小为 0.01")
    private BigDecimal betAmount;

    /**
     * 模拟结果控制：RANDOM / WIN / LOSE，默认 RANDOM
     */
    private String outcome = "RANDOM";
}
