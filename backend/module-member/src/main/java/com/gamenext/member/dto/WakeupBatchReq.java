package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class WakeupBatchReq {

    @NotEmpty(message = "请选择至少一位会员")
    private List<Long> userIds;

    private Boolean sendSiteMessage = Boolean.TRUE;

    private String messageTitle;

    private String messageContent;

    @DecimalMin(value = "0.00", message = "唤醒彩金不能为负数")
    private BigDecimal bonusAmount;

    @DecimalMin(value = "0.00", message = "打码倍数不能为负数")
    private BigDecimal turnoverMultiplier;
}
