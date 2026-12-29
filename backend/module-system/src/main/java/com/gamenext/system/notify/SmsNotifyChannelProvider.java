package com.gamenext.system.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.system.entity.SysNotifyChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Slf4j
@Component
public class SmsNotifyChannelProvider implements NotifyChannelProvider {

    private static final DateTimeFormatter ALIYUN_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final RestClient restClient;

    public SmsNotifyChannelProvider() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String supportedChannelType() {
        return "SMS";
    }

    @Override
    public NotifySendResult send(SysNotifyChannel channel, JsonNode config, String target, String content) {
        String provider = text(config, "provider").toLowerCase();
        if (!StringUtils.hasText(provider) || "mock-sms".equals(provider) || "mock".equals(provider)) {
            return NotifySendResult.mockOk();
        }
        if (!StringUtils.hasText(target)) {
            return NotifySendResult.fail("接收手机号不能为空");
        }

        return switch (provider) {
            case "aliyun" -> sendAliyun(config, target.trim(), content);
            case "twilio" -> sendTwilio(config, target.trim(), content);
            case "custom_http" -> sendCustomHttp(config, target.trim(), content);
            default -> NotifySendResult.fail("不支持的短信通道 provider: " + provider);
        };
    }

    private NotifySendResult sendAliyun(JsonNode config, String phone, String content) {
        String accessKeyId = text(config, "accessKeyId");
        String accessKeySecret = text(config, "accessKeySecret");
        String signName = text(config, "signName");
        String templateCode = text(config, "templateCode");
        String endpoint = StringUtils.hasText(text(config, "endpoint"))
                ? text(config, "endpoint") : "https://dysmsapi.aliyuncs.com";

        if (!StringUtils.hasText(accessKeyId) || !StringUtils.hasText(accessKeySecret)
                || !StringUtils.hasText(signName) || !StringUtils.hasText(templateCode)) {
            return NotifySendResult.fail("阿里云短信配置缺少 accessKeyId/accessKeySecret/signName/templateCode");
        }

        try {
            TreeMap<String, String> params = new TreeMap<>();
            params.put("AccessKeyId", accessKeyId);
            params.put("Action", "SendSms");
            params.put("Format", "JSON");
            params.put("PhoneNumbers", phone);
            params.put("RegionId", StringUtils.hasText(text(config, "regionId")) ? text(config, "regionId") : "cn-hangzhou");
            params.put("SignName", signName);
            params.put("SignatureMethod", "HMAC-SHA1");
            params.put("SignatureNonce", UUID.randomUUID().toString());
            params.put("SignatureVersion", "1.0");
            params.put("TemplateCode", templateCode);
            params.put("TemplateParam", buildAliyunTemplateParam(config, content));
            params.put("Timestamp", ALIYUN_TS_FMT.format(Instant.now()));
            params.put("Version", "2017-05-25");

            StringBuilder canonicalQuery = new StringBuilder();
            for (Map.Entry<String, String> entry : params.entrySet()) {
                if (!canonicalQuery.isEmpty()) {
                    canonicalQuery.append('&');
                }
                canonicalQuery.append(percentEncode(entry.getKey())).append('=').append(percentEncode(entry.getValue()));
            }
            String stringToSign = "POST&%2F&" + percentEncode(canonicalQuery.toString());
            String signature = hmacSha1Base64(accessKeySecret + "&", stringToSign);

            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            params.forEach(form::add);
            form.add("Signature", signature);

            JsonNode resp = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);

            if (resp != null && "OK".equalsIgnoreCase(resp.path("Code").asText())) {
                String bizId = resp.path("BizId").asText("");
                return NotifySendResult.ok(StringUtils.hasText(bizId) ? bizId : "ali-" + System.currentTimeMillis());
            }
            String errMsg = resp != null ? resp.path("Message").asText("阿里云短信发送失败") : "阿里云短信无响应";
            return NotifySendResult.fail(truncateError(errMsg));
        } catch (Exception ex) {
            log.warn("Aliyun SMS send failed for target={}: {}", phone, ex.getMessage());
            return NotifySendResult.fail(truncateError(ex.getMessage()));
        }
    }

    private NotifySendResult sendTwilio(JsonNode config, String phone, String content) {
        String accountSid = text(config, "accountSid");
        String authToken = text(config, "authToken");
        String from = text(config, "from");
        String apiBase = StringUtils.hasText(text(config, "apiBase")) ? text(config, "apiBase") : "https://api.twilio.com";
        if (apiBase.endsWith("/")) {
            apiBase = apiBase.substring(0, apiBase.length() - 1);
        }
        if (!StringUtils.hasText(accountSid) || !StringUtils.hasText(authToken) || !StringUtils.hasText(from)) {
            return NotifySendResult.fail("Twilio 配置缺少 accountSid/authToken/from");
        }

        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("To", phone);
            form.add("From", from);
            form.add("Body", content);

            String basicAuth = Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));
            JsonNode resp = restClient.post()
                    .uri(apiBase + "/2010-04-01/Accounts/" + accountSid + "/Messages.json")
                    .header("Authorization", "Basic " + basicAuth)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);

            if (resp != null && StringUtils.hasText(resp.path("sid").asText())) {
                return NotifySendResult.ok(resp.path("sid").asText());
            }
            return NotifySendResult.fail("Twilio 发送失败，未返回 sid");
        } catch (Exception ex) {
            log.warn("Twilio SMS send failed for target={}: {}", phone, ex.getMessage());
            return NotifySendResult.fail(truncateError(ex.getMessage()));
        }
    }

    private NotifySendResult sendCustomHttp(JsonNode config, String phone, String content) {
        String url = text(config, "url");
        if (!StringUtils.hasText(url)) {
            return NotifySendResult.fail("custom_http 短信配置缺少 url");
        }
        String targetField = StringUtils.hasText(text(config, "targetField")) ? text(config, "targetField") : "target";
        String contentField = StringUtils.hasText(text(config, "contentField")) ? text(config, "contentField") : "content";
        String apiKey = text(config, "apiKey");

        try {
            Map<String, Object> body = new HashMap<>();
            body.put(targetField, phone);
            body.put(contentField, content);

            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON);
            if (StringUtils.hasText(apiKey)) {
                spec.header("Authorization", "Bearer " + apiKey);
            }
            JsonNode headersNode = config.path("headers");
            if (headersNode.isObject()) {
                headersNode.fields().forEachRemaining(e -> spec.header(e.getKey(), e.getValue().asText("")));
            }
            JsonNode resp = spec.body(body).retrieve().body(JsonNode.class);
            String msgId = null;
            if (resp != null) {
                for (String key : new String[]{"messageId", "msgId", "id", "sid"}) {
                    if (StringUtils.hasText(resp.path(key).asText())) {
                        msgId = resp.path(key).asText();
                        break;
                    }
                }
            }
            return NotifySendResult.ok(StringUtils.hasText(msgId) ? msgId : "http-" + System.currentTimeMillis());
        } catch (Exception ex) {
            log.warn("Custom HTTP SMS send failed for target={}: {}", phone, ex.getMessage());
            return NotifySendResult.fail(truncateError(ex.getMessage()));
        }
    }

    private static String buildAliyunTemplateParam(JsonNode config, String content) {
        String paramKey = StringUtils.hasText(text(config, "templateParamKey")) ? text(config, "templateParamKey") : "code";
        String safeVal = content.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"" + paramKey + "\":\"" + safeVal + "\"}";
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

    private static String text(JsonNode node, String field) {
        JsonNode child = node.path(field);
        return child.isMissingNode() || child.isNull() ? "" : child.asText("").trim();
    }

    private static String truncateError(String msg) {
        if (!StringUtils.hasText(msg)) {
            return "短信发送失败";
        }
        return msg.length() > 480 ? msg.substring(0, 480) : msg;
    }
}
