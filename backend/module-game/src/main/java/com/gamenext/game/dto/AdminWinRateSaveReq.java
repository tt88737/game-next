package com.gamenext.game.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class AdminWinRateSaveReq {

    private Long id;

    private String gameKind;

    @NotBlank(message = "控盘模式不能为空")
    private String controlMode;

    @NotNull(message = "目标杀率不能为空")
    @DecimalMin(value = "0.0000", message = "目标杀率不能小于 0")
    @DecimalMax(value = "0.5000", message = "目标杀率不能大于 0.5")
    private BigDecimal targetKillRate;

    @NotNull(message = "最小触发奖池不能为空")
    @DecimalMin(value = "0.00", message = "最小触发奖池不能小于 0")
    private BigDecimal minPoolBet;

    @NotNull(message = "状态不能为空")
    private Integer status;

    private LocalDateTime updateTime;
}
