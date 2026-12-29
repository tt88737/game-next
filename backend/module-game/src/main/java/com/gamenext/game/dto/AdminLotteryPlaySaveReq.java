package com.gamenext.game.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AdminLotteryPlaySaveReq {

    @NotBlank(message = "玩法名称不能为空")
    private String playName;

    @NotNull(message = "赔率不能为空")
    private BigDecimal odds;

    @NotNull(message = "单注最小金额不能为空")
    @DecimalMin(value = "1.00", message = "单注最小金额不能小于1.00")
    private BigDecimal minBet;

    @NotNull(message = "单注最大金额不能为空")
    private BigDecimal maxBet;

    private BigDecimal periodMaxBet;

    @NotNull(message = "状态不能为空")
    private Integer status;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;
}
