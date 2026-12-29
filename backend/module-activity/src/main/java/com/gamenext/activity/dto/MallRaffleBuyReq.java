package com.gamenext.activity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MallRaffleBuyReq {

    @NotNull(message = "夺宝商品 ID 不能为空")
    private Long productId;

    @Min(value = 1, message = "购买份数至少为 1")
    private Integer quantity = 1;
}
