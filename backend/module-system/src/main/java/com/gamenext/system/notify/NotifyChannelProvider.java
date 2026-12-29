package com.gamenext.system.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.system.entity.SysNotifyChannel;

/**
 * 消息通道外发策略接口
 */
public interface NotifyChannelProvider {

    String supportedChannelType();

    NotifySendResult send(SysNotifyChannel channel, JsonNode config, String target, String content);
}
