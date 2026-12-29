package com.gamenext.system.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.common.http.ProxySpec;
import com.gamenext.common.http.ThirdHttpClient;
import com.gamenext.common.http.ThirdHttpResponse;
import com.gamenext.system.entity.SysNotifyChannel;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class EmailNotifyChannelProvider implements NotifyChannelProvider {

    private static final String MOCK_HOST = "smtp.mock.local";
    private static final String DEFAULT_ALIYUN_DM_ENDPOINT = "https://dm.aliyuncs.com";
    private static final DateTimeFormatter ALIYUN_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final ConcurrentHashMap<String, JavaMailSenderImpl> senderCache = new ConcurrentHashMap<>();
    private final ThirdHttpClient thirdHttpClient;
    private final ObjectMapper objectMapper;

    public EmailNotifyChannelProvider() {
        this(new ThirdHttpClient(), new ObjectMapper());
    }

    @Autowired
    public EmailNotifyChannelProvider(ThirdHttpClient thirdHttpClient, ObjectMapper objectMapper) {
        this.thirdHttpClient = thirdHttpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public String supportedChannelType() {
        return "EMAIL";
    }

    @Override
    public NotifySendResult send(SysNotifyChannel channel, JsonNode config, String target, String content) {
        String provider = text(config, "provider").toLowerCase(Locale.ROOT);
        if ("aliyun_dm".equals(provider)) {
            if (!StringUtils.hasText(target)) {
                return NotifySendResult.fail("收件邮箱不能为空");
            }
            return sendAliyunDirectMail(config, target.trim(), content);
        }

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

    private NotifySendResult sendAliyunDirectMail(JsonNode config, String toAddress, String content) {
        String accessKeyId = text(config, "accessKeyId");
        String accessKeySecret = text(config, "accessKeySecret");
        String accountName = StringUtils.hasText(text(config, "accountName"))
                ? text(config, "accountName") : text(config, "from");
        String replyToAddress = StringUtils.hasText(text(config, "replyToAddress"))
                ? text(config, "replyToAddress") : "false";
        String endpoint = StringUtils.hasText(text(config, "endpoint"))
                ? text(config, "endpoint") : DEFAULT_ALIYUN_DM_ENDPOINT;
        String addressType = StringUtils.hasText(text(config, "addressType"))
                ? text(config, "addressType") : "1";
        String regionId = StringUtils.hasText(text(config, "regionId"))
                ? text(config, "regionId") : "cn-hangzhou";
        String fromAlias = text(config, "fromAlias");
        String subject = StringUtils.hasText(text(config, "subject"))
                ? text(config, "subject") : "GameNext Notification";

        if (!StringUtils.hasText(accessKeyId) || !StringUtils.hasText(accessKeySecret) || !StringUtils.hasText(accountName)) {
            return NotifySendResult.fail("阿里云 DirectMail 配置缺少 accessKeyId/accessKeySecret/accountName");
        }

        try {
            TreeMap<String, String> params = new TreeMap<>();
            params.put("AccessKeyId", accessKeyId);
            params.put("AccountName", accountName);
            params.put("Action", "SingleSendMail");
            params.put("AddressType", addressType);
            params.put("Format", "JSON");
            if (StringUtils.hasText(fromAlias)) {
                params.put("FromAlias", fromAlias);
            }
            boolean isHtml = content != null && content.contains("<") && content.contains(">");
            params.put(isHtml ? "HtmlBody" : "TextBody", content == null ? "" : content);
            params.put("RegionId", regionId);
            params.put("ReplyToAddress", replyToAddress);
            params.put("SignatureMethod", "HMAC-SHA1");
            params.put("SignatureNonce", UUID.randomUUID().toString());
            params.put("SignatureVersion", "1.0");
            params.put("Subject", subject);
            params.put("Timestamp", ALIYUN_TS_FMT.format(Instant.now()));
            params.put("ToAddress", toAddress);
            params.put("Version", "2015-11-23");

            StringBuilder canonicalQuery = new StringBuilder();
            for (Map.Entry<String, String> entry : params.entrySet()) {
                if (!canonicalQuery.isEmpty()) {
                    canonicalQuery.append('&');
                }
                canonicalQuery.append(percentEncode(entry.getKey())).append('=').append(percentEncode(entry.getValue()));
            }
            String stringToSign = "POST&%2F&" + percentEncode(canonicalQuery.toString());
            String signature = hmacSha1Base64(accessKeySecret + "&", stringToSign);

            if (config.path("dryRun").asBoolean(false)) {
                return NotifySendResult.ok("alidm-dry-" + System.currentTimeMillis());
            }

            Map<String, Object> form = new LinkedHashMap<>(params);
            form.put("Signature", signature);

            ProxySpec proxySpec = parseProxy(config);
            ThirdHttpResponse resp = thirdHttpClient.postForm(endpoint, null, form, proxySpec);
            if (resp.error() != null) {
                return NotifySendResult.fail(truncateError("阿里云 DirectMail 请求异常: " + resp.error()));
            }
            if (resp.is2xx() && StringUtils.hasText(resp.body())) {
                JsonNode parsed = objectMapper.readTree(resp.body());
                String requestId = parsed.path("RequestId").asText("");
                if (StringUtils.hasText(requestId) && !StringUtils.hasText(parsed.path("Code").asText(""))) {
                    return NotifySendResult.ok(requestId);
                }
                String errMsg = parsed.path("Message").asText("阿里云 DirectMail 发送失败");
                return NotifySendResult.fail(truncateError(errMsg));
            }
            return NotifySendResult.fail(truncateError("阿里云 DirectMail 发送失败 (HTTP " + resp.statusCode() + ")"));
        } catch (Exception ex) {
            log.warn("Aliyun DirectMail send failed for target={}: {}", toAddress, ex.getMessage());
            return NotifySendResult.fail(truncateError(ex.getMessage()));
        }
    }

    private static ProxySpec parseProxy(JsonNode config) {
        JsonNode proxyNode = config.path("proxy");
        String host = proxyNode.isObject() ? text(proxyNode, "host") : text(config, "proxyHost");
        int port = proxyNode.isObject() ? proxyNode.path("port").asInt(0) : config.path("proxyPort").asInt(0);
        String username = proxyNode.isObject() ? text(proxyNode, "username") : text(config, "proxyUsername");
        String password = proxyNode.isObject() ? text(proxyNode, "password") : text(config, "proxyPassword");
        if (StringUtils.hasText(host) && port > 0) {
            return new ProxySpec(host, port, username, password);
        }
        return null;
    }

    private static String percentEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private static String hmacSha1Base64(String key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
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
