package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ChampionshipCreateReq {

    @NotBlank(message = "锦标赛名称不能为空")
    private String title;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

    @NotNull(message = "奖池金额不能为空")
    @DecimalMin(value = "0.00", message = "奖池金额不能为负数")
    private BigDecimal prizePool;

    private String rewardTiersJson;

    private Integer fillVirtualBots = 1;
}
