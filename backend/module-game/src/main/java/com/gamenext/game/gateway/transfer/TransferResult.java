package com.gamenext.game.gateway.transfer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Transfer 上下分及查单统一结果模型。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferResult {

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_FAILED = "FAILED";

    private boolean success;
    private String status;
    private String orderNo;
    private String externalTxId;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private String message;
    private String rawResponse;

    public static TransferResult ok(String orderNo, String externalTxId, BigDecimal amount, String message, String rawResponse) {
        return TransferResult.builder()
                .success(true)
                .status(STATUS_SUCCESS)
                .orderNo(orderNo)
                .externalTxId(externalTxId == null ? "" : externalTxId)
                .amount(amount)
                .message(message == null ? "OK" : message)
                .rawResponse(rawResponse)
                .build();
    }

    public static TransferResult pending(String orderNo, String externalTxId, BigDecimal amount, String message, String rawResponse) {
        return TransferResult.builder()
                .success(false)
                .status(STATUS_PENDING)
                .orderNo(orderNo)
                .externalTxId(externalTxId == null ? "" : externalTxId)
                .amount(amount)
                .message(message == null ? "处理中" : message)
                .rawResponse(rawResponse)
                .build();
    }

    public static TransferResult fail(String orderNo, BigDecimal amount, String message, String rawResponse) {
        return TransferResult.builder()
                .success(false)
                .status(STATUS_FAILED)
                .orderNo(orderNo)
                .externalTxId("")
                .amount(amount)
                .message(message == null ? "转账失败" : message)
                .rawResponse(rawResponse)
                .build();
    }
}
