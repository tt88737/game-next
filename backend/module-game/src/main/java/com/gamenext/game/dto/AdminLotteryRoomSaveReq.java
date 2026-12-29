package com.gamenext.game.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminLotteryRoomSaveReq {

    @NotBlank(message = "房间名称不能为空")
    private String roomName;

    @NotNull(message = "提前封盘秒数不能为空")
    @Min(value = 1, message = "提前封盘秒数不能小于1")
    private Integer closeBeforeSeconds;

    @NotNull(message = "状态不能为空")
    private Integer status;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;
}
