package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 通用会员聚合金额行对象（兼容 MySQL / H2 大小写映射）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserAmountDTO {

    private Long userId;
    private BigDecimal totalAmount;
}
