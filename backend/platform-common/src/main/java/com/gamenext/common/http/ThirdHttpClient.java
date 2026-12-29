package com.gamenext.common.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.Authenticator;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 公共三方 HTTP 客户端：统一管理超时、代理与异常收口。
 */
@Slf4j
@Component
public class ThirdHttpClient {

    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(5);
    public static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(10);

    private final ObjectMapper objectMapper;
    private final HttpClient defaultClient;
    private final ConcurrentHashMap<String, HttpClient> proxyClientCache = new ConcurrentHashMap<>();

    public ThirdHttpClient() {
        this(new ObjectMapper());
    }

    @Autowired
    public ThirdHttpClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.defaultClient = HttpClient.newBuilder()
                .connectTimeout(DEFAULT_CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public ThirdHttpResponse postJson(String url, Map<String, String> headers, Object bodyObj, ProxySpec proxySpec) {
        long startNs = System.nanoTime();
        try {
            String jsonBody;
            if (bodyObj == null) {
                jsonBody = "{}";
            } else if (bodyObj instanceof String str) {
                jsonBody = str;
            } else {
                jsonBody = objectMapper.writeValueAsString(bodyObj);
            }
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(DEFAULT_READ_TIMEOUT)
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
            applyHeaders(builder, headers);
            return execute(builder.build(), proxySpec, startNs);
        } catch (Exception ex) {
            return handleException("POST_JSON", url, ex, startNs);
        }
    }

    public ThirdHttpResponse postForm(String url, Map<String, String> headers, Map<String, ?> formParams, ProxySpec proxySpec) {
        long startNs = System.nanoTime();
        try {
            String encodedForm = encodeForm(formParams);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(DEFAULT_READ_TIMEOUT)
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(encodedForm, StandardCharsets.UTF_8));
            applyHeaders(builder, headers);
            return execute(builder.build(), proxySpec, startNs);
        } catch (Exception ex) {
            return handleException("POST_FORM", url, ex, startNs);
        }
    }

    public ThirdHttpResponse get(String url, Map<String, String> headers, ProxySpec proxySpec) {
        long startNs = System.nanoTime();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(DEFAULT_READ_TIMEOUT)
                    .GET();
            applyHeaders(builder, headers);
            return execute(builder.build(), proxySpec, startNs);
        } catch (Exception ex) {
            return handleException("GET", url, ex, startNs);
        }
    }

    private ThirdHttpResponse execute(HttpRequest request, ProxySpec proxySpec, long startNs) {
        try {
            HttpClient client = resolveClient(proxySpec);
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            return new ThirdHttpResponse(response.statusCode(), response.body(), null, latencyMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return handleException(request.method(), request.uri().toString(), ie, startNs);
        } catch (Exception ex) {
            return handleException(request.method(), request.uri().toString(), ex, startNs);
        }
    }

    private HttpClient resolveClient(ProxySpec proxySpec) {
        if (proxySpec == null || !proxySpec.isValid()) {
            return defaultClient;
        }
        String cacheKey = proxySpec.host().trim() + ":" + proxySpec.port() + "|"
                + (proxySpec.username() == null ? "" : proxySpec.username()) + "|"
                + (proxySpec.password() == null ? "" : proxySpec.password().hashCode());
        return proxyClientCache.computeIfAbsent(cacheKey, k -> {
            HttpClient.Builder builder = HttpClient.newBuilder()
                    .connectTimeout(DEFAULT_CONNECT_TIMEOUT)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .proxy(ProxySelector.of(new InetSocketAddress(proxySpec.host().trim(), proxySpec.port())));
            if (proxySpec.hasAuth()) {
                char[] pwd = proxySpec.password() == null ? new char[0] : proxySpec.password().toCharArray();
                builder.authenticator(new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(proxySpec.username(), pwd);
                    }
                });
            }
            return builder.build();
        });
    }

    private static void applyHeaders(HttpRequest.Builder builder, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (StringUtils.hasText(entry.getKey()) && entry.getValue() != null) {
                builder.header(entry.getKey().trim(), entry.getValue());
            }
        }
    }

    private static String encodeForm(Map<String, ?> formParams) {
        if (formParams == null || formParams.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ?> entry : formParams.entrySet()) {
            if (!StringUtils.hasText(entry.getKey()) || entry.getValue() == null) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(String.valueOf(entry.getValue()), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static ThirdHttpResponse handleException(String method, String url, Exception ex, long startNs) {
        long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
        String err = ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "unknown error" : ex.getMessage());
        log.warn("ThirdHttpClient {} {} failed in {}ms: {}", method, url, latencyMs, err);
        return new ThirdHttpResponse(0, null, err, latencyMs);
    }
}
