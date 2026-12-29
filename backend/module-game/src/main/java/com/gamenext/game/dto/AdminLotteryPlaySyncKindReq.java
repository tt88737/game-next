package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AdminLotteryPlaySyncKindReq {

    @NotBlank(message = "源彩种不能为空")
    private String sourceGameKind;

    @NotBlank(message = "目标彩种不能为空")
    private String targetGameKind;
}
