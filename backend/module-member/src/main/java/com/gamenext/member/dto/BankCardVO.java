package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BankCardVO {

    private Long id;
    private String bankName;
    private String accountName;
    private String cardNo;
    private String ifscCode;
    private String accountType;
    private String network;
    private String pixKeyType;
    private String taxId;
    private String walletAccount;
    private Integer isDefault;
    private LocalDateTime createTime;
}
