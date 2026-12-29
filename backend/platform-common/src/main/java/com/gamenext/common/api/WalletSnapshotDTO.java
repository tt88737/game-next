package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 会员钱包只读快照契约 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WalletSnapshotDTO {

    private Long userId;
    private BigDecimal balance;
    private BigDecimal frozenBalance;
    private BigDecimal requiredTurnover;
}
