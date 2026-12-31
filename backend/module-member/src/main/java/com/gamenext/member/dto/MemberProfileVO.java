package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemberProfileVO {

    private Long id;
    private String account;
    private String nickname;
    private String avatar;
    private String email;
    private String phone;
    private Boolean totpEnabled;
    private Integer status;
    private Integer isTest;
    private String kycStatus;
    private Long groupId;
    private String groupName;
    private LocalDateTime createTime;
    private BigDecimal balance;
    private BigDecimal frozenBalance;
    private BigDecimal requiredTurnover;

    public MemberProfileVO(Long id, String account, String nickname, Integer status, LocalDateTime createTime) {
        this.id = id;
        this.account = account;
        this.nickname = nickname;
        this.status = status;
        this.createTime = createTime;
    }

    public MemberProfileVO(Long id, String account, String nickname, Integer status, Integer isTest, LocalDateTime createTime) {
        this.id = id;
        this.account = account;
        this.nickname = nickname;
        this.status = status;
        this.isTest = isTest;
        this.createTime = createTime;
    }
}
