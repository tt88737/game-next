package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MemberReturnVisitCreateReq {

    @NotNull(message = "会员ID不能为空")
    private Long userId;

    @NotBlank(message = "回访结果不能为空")
    private String visitResult;

    private String remark;
}
