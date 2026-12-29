package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class GiftCodeCreateReq {

    private String batchNo;

    private String code;

    @NotBlank(message = "活动标题不能为空")
    private String title;

    @NotNull(message = "红包金额不能为空")
    @DecimalMin(value = "0.01", message = "红包金额必须大于 0")
    private BigDecimal rewardAmount;

    @NotNull(message = "总份数不能为空")
    @Min(value = 1, message = "总份数至少为 1")
    private Integer totalCount;

    /**
     * 可选：批量生成码数量（不传或为 1 时生成单码）
     */
    private Integer batchCount;

    @NotNull(message = "过期时间不能为空")
    private LocalDateTime expireTime;

    private Integer status;
}
