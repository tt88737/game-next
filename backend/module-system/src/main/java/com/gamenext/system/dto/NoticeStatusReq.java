package com.gamenext.system.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class NoticeStatusReq {

    @NotNull(message = "状态不能为空")
    private Integer status;
}
