package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class SysUserVO {

    private Long id;
    private String username;
    private String nickname;
    private Integer status;
    private Integer totpEnabled;
    private Boolean totpBound;
    private LocalDateTime createTime;
    private List<Long> roleIds;
    private List<String> roleNames;
}
