package com.gamenext.finance.dto;

import com.gamenext.common.api.BankCardSnapshotDTO;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class WithdrawOrderVO {

    private Long id;
    private String orderNo;
    private Long userId;
    private String memberAccount;
    private Long bankCardId;
    private String bankSnapshotJson;
    private BankCardSnapshotDTO bankSnapshot;
    private BigDecimal amount;
    private BigDecimal feeAmount;
    private BigDecimal actualAmount;
    private Long channelId;
    private String channelCode;
    private String thirdPartyOrderNo;
    private String payoutStatus;
    private String payoutErrorMsg;
    private LocalDateTime paidTime;
    private Integer status;
    private String auditBy;
    private LocalDateTime auditTime;
    private Long lockAdminId;
    private String lockAdminName;
    private LocalDateTime lockedAt;
    private String riskStatus;
    private String riskRemark;
    private String remark;
    private LocalDateTime createTime;
}
