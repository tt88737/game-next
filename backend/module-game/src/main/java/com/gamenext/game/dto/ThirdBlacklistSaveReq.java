package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ThirdBlacklistSaveReq {

    private Long userId;

    @Size(max = 64, message = "会员账号长度不能超过64")
    private String account;

    @NotBlank(message = "厂商编码不能为空")
    @Size(max = 32, message = "厂商编码长度不能超过32")
    private String providerCode;

    @Size(max = 255, message = "封禁原因长度不能超过255")
    private String reason;
}
