package com.gamenext.system.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SysRoleVO {

    private Long id;
    private String roleCode;
    private String roleName;
    private Integer status;
}
