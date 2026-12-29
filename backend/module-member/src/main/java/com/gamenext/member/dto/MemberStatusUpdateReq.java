package com.gamenext.member.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MemberStatusUpdateReq {

    @NotNull(message = "状态不能为空")
    private Integer status;
}
