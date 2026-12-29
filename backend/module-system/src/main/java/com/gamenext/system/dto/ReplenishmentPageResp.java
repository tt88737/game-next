package com.gamenext.system.dto;

import com.gamenext.system.entity.OpsReplenishmentRecord;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentPageResp {

    private List<OpsReplenishmentRecord> records;
    private long total;
    private long pageNo;
    private long pageSize;
    private long pendingCount;
    private BigDecimal approvedAmount;
    private long todayCount;
}
