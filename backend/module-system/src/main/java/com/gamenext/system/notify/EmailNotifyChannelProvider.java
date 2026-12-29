package com.gamenext.system.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.system.entity.SysNotifyChannel;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class EmailNotifyChannelProvider implements NotifyChannelProvider {

    private static final String MOCK_HOST = "smtp.mock.local";
    private final ConcurrentHashMap<String, JavaMailSenderImpl> senderCache = new ConcurrentHashMap<>();

    @Override
    public String supportedChannelType() {
        return "EMAIL";
    }

    @Override
    public NotifySendResult send(SysNotifyChannel channel, JsonNode config, String target, String content) {
        String host = text(config, "host");
        if (!StringUtils.hasText(host) || MOCK_HOST.equalsIgnoreCase(host)) {
            return NotifySendResult.mockOk();
        }
        if (!StringUtils.hasText(target)) {
            return NotifySendResult.fail("收件邮箱不能为空");
        }

        boolean ssl = config.path("ssl").asBoolean(false);
        boolean starttls = config.path("starttls").asBoolean(!ssl);
        int port = config.path("port").asInt(ssl ? 465 : 587);
        String username = text(config, "username");
        String password = text(config, "password");
        String from = StringUtils.hasText(text(config, "from")) ? text(config, "from") : username;
        String subject = StringUtils.hasText(text(config, "subject")) ? text(config, "subject") : "GameNext Notification";

        if (!StringUtils.hasText(from)) {
            return NotifySendResult.fail("SMTP 配置缺少发件人 from/username");
        }

        try {
            JavaMailSenderImpl sender = getOrCreateSender(host, port, username, password, starttls, ssl);
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(target.trim());
            helper.setSubject(subject);
            helper.setText(content, content.contains("<") && content.contains(">"));
            sender.send(message);
            String msgId = message.getMessageID();
            return NotifySendResult.ok(StringUtils.hasText(msgId) ? msgId : "smtp-" + System.currentTimeMillis());
        } catch (Exception ex) {
            log.warn("SMTP send failed for target={}: {}", target, ex.getMessage());
            return NotifySendResult.fail(truncateError(ex.getMessage()));
        }
    }

    private JavaMailSenderImpl getOrCreateSender(String host, int port, String username, String password,
                                                 boolean starttls, boolean ssl) {
        String key = sha256(host + "|" + port + "|" + username + "|" + password + "|" + starttls + "|" + ssl);
        return senderCache.computeIfAbsent(key, k -> {
            JavaMailSenderImpl impl = new JavaMailSenderImpl();
            impl.setHost(host);
            impl.setPort(port);
            impl.setDefaultEncoding(StandardCharsets.UTF_8.name());
            if (StringUtils.hasText(username)) {
                impl.setUsername(username);
            }
            if (StringUtils.hasText(password)) {
                impl.setPassword(password);
            }
            Properties props = impl.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", String.valueOf(StringUtils.hasText(username)));
            props.put("mail.smtp.starttls.enable", String.valueOf(starttls));
            props.put("mail.smtp.ssl.enable", String.valueOf(ssl));
            props.put("mail.smtp.connectiontimeout", "3000");
            props.put("mail.smtp.timeout", "5000");
            props.put("mail.smtp.writetimeout", "5000");
            return impl;
        });
    }

    private static String text(JsonNode node, String field) {
        JsonNode child = node.path(field);
        return child.isMissingNode() || child.isNull() ? "" : child.asText("").trim();
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    private static String truncateError(String msg) {
        if (!StringUtils.hasText(msg)) {
            return "SMTP 发送失败";
        }
        return msg.length() > 480 ? msg.substring(0, 480) : msg;
    }
}
