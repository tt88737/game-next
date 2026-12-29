package com.gamenext.game.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class AdminLotteryPlayBatchUpdateReq {

    @NotEmpty(message = "请选择要修改的玩法")
    private List<Long> ids;

    private BigDecimal minBet;

    private BigDecimal maxBet;

    private BigDecimal periodMaxBet;

    private Integer status;
}
