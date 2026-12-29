package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RebateConfigUpdateReq {
    private Long id;
    private Integer levelNo;

    @NotBlank(message = "层级名称不能为空")
    private String levelName;

    @NotNull(message = "返佣比例不能为空")
    @DecimalMin(value = "0", message = "返佣比例不能小于 0")
    @DecimalMax(value = "0.1", message = "返佣比例不能大于 0.1")
    private BigDecimal rebateRate;

    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态仅支持 0 或 1")
    @Max(value = 1, message = "状态仅支持 0 或 1")
    private Integer status;

    private LocalDateTime updateTime;
}
