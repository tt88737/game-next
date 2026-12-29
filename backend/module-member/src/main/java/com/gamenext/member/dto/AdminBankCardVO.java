package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminBankCardVO {

    private Long id;
    private String cardType;
    private String bankName;
    private String accountNo;
    private String accountName;
    private String network;
    private Integer isDefault;
    private Integer status;
}
