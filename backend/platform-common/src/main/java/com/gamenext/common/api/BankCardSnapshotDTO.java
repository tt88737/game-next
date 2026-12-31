package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 会员银行卡快照契约 DTO，用于提现下单固化银行卡信息。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BankCardSnapshotDTO {

    private Long id;
    private Long userId;
    private String bankName;
    private String accountName;
    private String cardNo;
    private String ifscCode;
    private String accountType;
    private String network;
    private String pixKeyType;
    private String taxId;
    private String walletAccount;
}
