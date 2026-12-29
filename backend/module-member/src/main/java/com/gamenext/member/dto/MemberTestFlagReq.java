package com.gamenext.member.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MemberTestFlagReq {

    @NotNull(message = "测试标记不能为空")
    private Integer isTest;
}
