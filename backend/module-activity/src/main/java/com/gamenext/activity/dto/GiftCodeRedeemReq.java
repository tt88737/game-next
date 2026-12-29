package com.gamenext.activity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class GiftCodeRedeemReq {

    @NotBlank(message = "请输入兑换码")
    private String code;
}
