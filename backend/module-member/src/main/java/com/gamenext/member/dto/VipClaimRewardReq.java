package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class VipClaimRewardReq {

    @NotBlank(message = "礼金类型不能为空")
    private String rewardType;

    @NotNull(message = "VIP等级不能为空")
    private Integer levelId;
}
