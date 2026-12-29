package com.gamenext.game.gateway.transfer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 三方厂商连通性测试结果。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferConnectionResult {

    private boolean ok;
    private boolean connected;
    private long latencyMs;
    private String message;
    private String providerCode;

    public static TransferConnectionResult success(String providerCode, long latencyMs, String message) {
        return TransferConnectionResult.builder()
                .ok(true)
                .connected(true)
                .latencyMs(Math.max(latencyMs, 0L))
                .message(message == null ? "连通成功" : message)
                .providerCode(providerCode)
                .build();
    }

    public static TransferConnectionResult failure(String providerCode, long latencyMs, String message) {
        return TransferConnectionResult.builder()
                .ok(false)
                .connected(false)
                .latencyMs(Math.max(latencyMs, 0L))
                .message(message == null ? "连通失败" : message)
                .providerCode(providerCode)
                .build();
    }
}
