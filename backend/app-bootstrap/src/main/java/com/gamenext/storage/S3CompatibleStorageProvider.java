package com.gamenext.storage;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.PublicUrlGuard;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * 纯 JDK 21 实现的 S3 兼容对象存储上传器（支持 Cloudflare R2 / AWS S3 / 阿里云 OSS S3 端点）
 * 使用标准 AWS Signature V4 (AWS4-HMAC-SHA256) 与统一 PublicUrlGuard SSRF 防护
 */
@Slf4j
@Component
public class S3CompatibleStorageProvider {

    private static final DateTimeFormatter AMZ_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final DateTimeFormatter DATE_STAMP_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public String store(
            String endpoint,
            String bucket,
            String region,
            String accessKey,
            String secretKey,
            String cdnBaseUrl,
            String objectKey,
            byte[] bytes,
            String contentType
    ) {
        String cleanEndpoint = stripTrailingSlash(endpoint);
        String cleanBucket = bucket == null ? "" : bucket.trim();
        if (!cleanBucket.matches("^[a-zA-Z0-9._-]{1,100}$") || cleanBucket.contains("..")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "Bucket 名称格式非法");
        }
        String cleanRegion = StringUtils.hasText(region) ? region.trim() : "auto";
        String cleanKey = objectKey == null ? "" : (objectKey.startsWith("/") ? objectKey.substring(1) : objectKey);
        if (!StringUtils.hasText(cleanKey) || cleanKey.contains("..") || cleanKey.contains("\\")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "对象路径非法");
        }

        assertSafePublicEndpoint(cleanEndpoint);
        if (StringUtils.hasText(cdnBaseUrl)) {
            assertSafePublicEndpoint(cdnBaseUrl);
        }

        String targetUrl = cleanEndpoint + "/" + cleanBucket + "/" + cleanKey;
        URI uri = URI.create(targetUrl);
        String host = uri.getRawAuthority();
        String canonicalUri = uri.getRawPath();

        ZonedDateTime nowUtc = ZonedDateTime.now(ZoneOffset.UTC);
        String amzDate = AMZ_DATE_FMT.format(nowUtc);
        String dateStamp = DATE_STAMP_FMT.format(nowUtc);
        String payloadHash = sha256Hex(bytes);
        String mime = StringUtils.hasText(contentType) ? contentType : "application/octet-stream";

        String authorization = buildSigV4Authorization(
                host, canonicalUri, mime, payloadHash, amzDate, dateStamp,
                cleanRegion, accessKey.trim(), secretKey.trim()
        );

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", mime)
                .header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", authorization)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String body = response.body() == null ? "" : response.body();
                String snippet = body.length() > 200 ? body.substring(0, 200) + "..." : body;
                log.error("S3 上传失败: status={}, key={}, bodySnippet={}", response.statusCode(), cleanKey, snippet);
                throw new BizException(ErrorCode.SYSTEM_ERROR, "云存储上传失败（HTTP " + response.statusCode() + "）");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("S3 上传异常: key={}, err={}", cleanKey, ex.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "云存储上传连接异常");
        }

        if (StringUtils.hasText(cdnBaseUrl)) {
            return stripTrailingSlash(cdnBaseUrl) + "/" + cleanKey;
        }
        return targetUrl;
    }

    public String buildSigV4Authorization(
            String host,
            String canonicalUri,
            String contentType,
            String payloadHash,
            String amzDate,
            String dateStamp,
            String region,
            String accessKey,
            String secretKey
    ) {
        String signedHeaders = "content-type;host;x-amz-content-sha256;x-amz-date";
        String canonicalHeaders = "content-type:" + contentType + "\n"
                + "host:" + host + "\n"
                + "x-amz-content-sha256:" + payloadHash + "\n"
                + "x-amz-date:" + amzDate + "\n";

        String canonicalRequest = "PUT\n"
                + canonicalUri + "\n"
                + "\n"
                + canonicalHeaders + "\n"
                + signedHeaders + "\n"
                + payloadHash;

        String credentialScope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n"
                + amzDate + "\n"
                + credentialScope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = getSignatureKey(secretKey, dateStamp, region, "s3");
        String signature = HexFormat.of().formatHex(hmacSha256(signingKey, stringToSign));

        return "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + credentialScope
                + ", SignedHeaders=" + signedHeaders
                + ", Signature=" + signature;
    }

    public static void assertSafePublicEndpoint(String url) {
        PublicUrlGuard.assertSafePublicHttpsUrl(url, "存储端点");
    }

    private byte[] getSignatureKey(String key, String dateStamp, String region, String service) {
        byte[] kDate = hmacSha256(("AWS4" + key).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        return hmacSha256(kService, "aws4_request");
    }

    private byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", ex);
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 计算失败", ex);
        }
    }

    private String stripTrailingSlash(String s) {
        String t = s.trim();
        while (t.endsWith("/")) {
            t = t.substring(0, t.length() - 1);
        }
        return t;
    }
}
