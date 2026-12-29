package com.gamenext.activity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class MallProductCreateReq {

    @NotBlank(message = "商品名称不能为空")
    private String title;

    @NotNull(message = "商品类型不能为空")
    private Integer kind;

    private String coverUrl;

    @NotNull(message = "所需积分不能为空")
    @Min(value = 1, message = "所需积分必须大于 0")
    private Long scoreCost;

    private Integer stock = 0;

    private Integer taskNum = 0;

    private BigDecimal prizeCash = BigDecimal.ZERO;

    private String presetCode;
}
