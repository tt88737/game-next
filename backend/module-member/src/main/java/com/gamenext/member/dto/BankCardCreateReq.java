package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BankCardCreateReq {

    @NotBlank(message = "银行名称不能为空")
    @Size(max = 64, message = "银行名称长度不能超过 64 字符")
    private String bankName;

    @NotBlank(message = "开户人姓名不能为空")
    @Size(max = 64, message = "开户人姓名长度不能超过 64 字符")
    private String accountName;

    @Size(max = 128, message = "银行卡号长度不能超过 128 字符")
    private String cardNo;

    @Size(max = 32, message = "IFSC 代码长度不能超过 32 字符")
    private String ifscCode;

    private String accountType;

    @Size(max = 24, message = "网络类型长度不能超过 24 字符")
    private String network;

    @Size(max = 24, message = "PIX 密钥类型长度不能超过 24 字符")
    private String pixKeyType;

    @Size(max = 32, message = "税号长度不能超过 32 字符")
    private String taxId;

    @Size(max = 128, message = "收款账号/钱包地址长度不能超过 128 字符")
    private String walletAccount;

    private Integer isDefault;
}
