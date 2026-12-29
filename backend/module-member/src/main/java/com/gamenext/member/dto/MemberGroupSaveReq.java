package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class MemberGroupSaveReq {

    private Long id;

    @NotBlank(message = "分组名称不能为空")
    private String groupName;

    private String remark;

    private Integer sortOrder = 1;

    private Integer status = 1;
}
