package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class BankCardCreateReq {

    @NotBlank(message = "银行名称不能为空")
    private String bankName;

    @NotBlank(message = "开户人姓名不能为空")
    private String accountName;

    @NotBlank(message = "银行卡号不能为空")
    private String cardNo;

    private String ifscCode;

    private String accountType;

    private String network;

    private Integer isDefault;
}
