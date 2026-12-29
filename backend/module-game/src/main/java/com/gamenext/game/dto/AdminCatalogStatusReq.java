package com.gamenext.game.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminCatalogStatusReq {

    @NotNull(message = "状态不能为空")
    private Integer status;
}
