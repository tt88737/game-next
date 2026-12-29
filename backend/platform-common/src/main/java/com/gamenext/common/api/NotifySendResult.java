package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一消息外发结果
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotifySendResult {

    private boolean success;
    private String sendStatus;
    private String providerMsgId;
    private String errorMsg;

    public static NotifySendResult ok(String providerMsgId) {
        return new NotifySendResult(true, "SUCCESS", providerMsgId, null);
    }

    public static NotifySendResult mockOk() {
        return new NotifySendResult(true, "MOCK_SUCCESS", "mock-" + System.currentTimeMillis(), null);
    }

    public static NotifySendResult fail(String errorMsg) {
        return new NotifySendResult(false, "FAIL", null, errorMsg);
    }
}
