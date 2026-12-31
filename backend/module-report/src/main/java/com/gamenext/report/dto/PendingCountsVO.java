package com.gamenext.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理端实时待办角标计数响应。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingCountsVO {

    private long pendingRechargeCount;
    private long pendingWithdrawCount;
    private long pendingReplenishCount;
    private long pendingWorkOrderCount;
    private long circuitOpenChannelCount;
    private long totalPendingCount;
    private int pollIntervalSeconds;
    private String serverTime;
}
