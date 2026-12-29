package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class SysUserUpdateReq {

    @NotBlank(message = "昵称不能为空")
    private String nickname;

    @NotEmpty(message = "至少分配一个角色")
    private List<Long> roleIds;
}
