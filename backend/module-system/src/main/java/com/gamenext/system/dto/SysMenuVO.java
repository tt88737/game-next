package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class SysMenuVO {

    private Long id;
    private Long parentId;
    private String menuName;
    private String path;
    private String component;
    private String icon;
    private String permission;
    private Integer menuType;
    private Integer sortOrder;
    private Integer visible;
    private LocalDateTime createTime;
    private List<SysMenuVO> children = new ArrayList<>();
}
