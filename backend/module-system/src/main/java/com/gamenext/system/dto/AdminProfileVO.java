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
    private List<String> roleCodes;
    private Boolean totpBound;
    private Boolean totpEnabled;
    private Boolean require2faHighRisk;
    private Boolean highRiskRoleWithout2fa;
    private LocalDateTime createTime;
}
