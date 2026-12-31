package com.gamenext.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class WithdrawBatchActionReq {

    @NotEmpty(message = "请选择要操作的提现订单")
    @Size(max = 100, message = "单次批量操作最多支持 100 条")
    private List<Long> ids;

    /**
     * 仅允许 WATCH / UNWATCH / REJECT。严禁 APPROVE / PAYOUT！
     */
    @NotBlank(message = "操作类型不能为空")
    private String action;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}
