package com.gamenext.game.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class AdminCatalogBatchStatusReq {

    @NotEmpty(message = "请选择要操作的游戏")
    @Size(max = 100, message = "单次批量操作最多支持 100 条")
    private List<Long> ids;

    @NotNull(message = "状态值不能为空")
    private Integer status;
}
