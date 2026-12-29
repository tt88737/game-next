package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class AdminProfileVO {

    private Long id;
    private String username;
    private String nickname;
    private List<String> roles;
    private Boolean totpBound;
    private Boolean totpEnabled;
    private LocalDateTime createTime;
}
