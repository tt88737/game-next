package com.gamenext.system.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.system.entity.SysNotifyChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
public class TelegramNotifyChannelProvider implements NotifyChannelProvider {

    private static final String DEFAULT_API_BASE = "https://api.telegram.org";
    private static final String MOCK_TOKEN = "mock-token";

    private final RestClient restClient;

    public TelegramNotifyChannelProvider() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String supportedChannelType() {
        return "TG_BOT";
    }

    @Override
    public NotifySendResult send(SysNotifyChannel channel, JsonNode config, String target, String content) {
        String botToken = text(config, "botToken");
        if (!StringUtils.hasText(botToken) || MOCK_TOKEN.equalsIgnoreCase(botToken)) {
            return NotifySendResult.mockOk();
        }
        String chatId = StringUtils.hasText(target) ? target.trim()
                : (StringUtils.hasText(text(config, "defaultChatId")) ? text(config, "defaultChatId") : text(config, "chatId"));
        if (!StringUtils.hasText(chatId)) {
            return NotifySendResult.fail("Telegram chat_id 不能为空");
        }
        String apiBase = StringUtils.hasText(text(config, "apiBase")) ? text(config, "apiBase") : DEFAULT_API_BASE;
        if (apiBase.endsWith("/")) {
            apiBase = apiBase.substring(0, apiBase.length() - 1);
        }
        String parseMode = StringUtils.hasText(text(config, "parseMode")) ? text(config, "parseMode") : "HTML";
        String url = apiBase + "/bot" + botToken + "/sendMessage";

        try {
            JsonNode resp = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "chat_id", chatId,
                            "text", content,
                            "parse_mode", parseMode
                    ))
                    .retrieve()
                    .body(JsonNode.class);

            if (resp != null && resp.path("ok").asBoolean(false)) {
                String messageId = resp.path("result").path("message_id").asText("");
                return NotifySendResult.ok(StringUtils.hasText(messageId) ? messageId : "tg-" + System.currentTimeMillis());
            }
            String desc = resp != null ? resp.path("description").asText("Telegram API 返回 ok=false") : "Telegram API 无响应";
            return NotifySendResult.fail(truncateError(desc));
        } catch (Exception ex) {
            log.warn("Telegram send failed for chatId={}: {}", chatId, ex.getMessage());
            return NotifySendResult.fail(truncateError(ex.getMessage()));
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode child = node.path(field);
        return child.isMissingNode() || child.isNull() ? "" : child.asText("").trim();
    }

    private static String truncateError(String msg) {
        if (!StringUtils.hasText(msg)) {
            return "Telegram 发送失败";
        }
        return msg.length() > 480 ? msg.substring(0, 480) : msg;
    }
}
