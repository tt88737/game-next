package com.gamenext.common.api;

/**
 * 跨模块统一消息发送接口（SMS / EMAIL / TG_BOT）
 */
public interface NotifySendApi {

    /**
     * 发送消息并记录发送日志
     *
     * @param channelType 通道类型：SMS / EMAIL / TG_BOT
     * @param target      接收目标（手机号 / 邮箱 / ChatID）
     * @param content     消息内容
     * @param bizType     业务场景标识（如 TEST / OTP_FORGET_PWD / OTP_BIND_CONTACT）
     * @return 发送结果
     */
    NotifySendResult send(String channelType, String target, String content, String bizType);

    default NotifySendResult send(String channelType, String target, String content) {
        return send(channelType, target, content, "GENERAL");
    }
}
