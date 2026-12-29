package com.gamenext.system.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SysMenuSaveReq {

    private Long parentId = 0L;

    @NotBlank(message = "菜单名称不能为空")
    private String menuName;

    private String path = "";
    private String component = "";
    private String icon = "";
    private String permission = "";

    @NotNull(message = "菜单类型不能为空")
    @Min(value = 1, message = "菜单类型只能为 1(目录)、2(菜单) 或 3(按钮)")
    @Max(value = 3, message = "菜单类型只能为 1(目录)、2(菜单) 或 3(按钮)")
    private Integer menuType = 2;

    private Integer sortOrder = 0;

    @Min(value = 0, message = "显隐值只能为 0 或 1")
    @Max(value = 1, message = "显隐值只能为 0 或 1")
    private Integer visible = 1;
}
