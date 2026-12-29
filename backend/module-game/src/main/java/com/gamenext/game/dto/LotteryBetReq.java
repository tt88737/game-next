package com.gamenext.game.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class LotteryBetReq {

    @NotBlank(message = "房间编码不能为空")
    private String roomCode;

    @NotBlank(message = "期号不能为空")
    private String issueNo;

    @NotBlank(message = "玩法编码不能为空")
    private String playCode;

    @NotBlank(message = "投注内容不能为空")
    private String betContent;

    @NotNull(message = "下注金额不能为空")
    @DecimalMin(value = "0.01", message = "下注金额最小为 0.01")
    private BigDecimal betAmount;
}
