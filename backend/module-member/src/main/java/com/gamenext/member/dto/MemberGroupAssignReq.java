package com.gamenext.member.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MemberGroupAssignReq {

    @NotNull(message = "分组ID不能为空")
    private Long groupId;
}
