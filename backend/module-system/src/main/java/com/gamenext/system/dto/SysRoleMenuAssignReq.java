package com.gamenext.system.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SysRoleMenuAssignReq {

    @NotNull(message = "菜单 ID 列表不能为空")
    private List<Long> menuIds;
}
