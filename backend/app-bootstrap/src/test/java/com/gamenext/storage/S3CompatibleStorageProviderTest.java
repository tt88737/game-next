package com.gamenext.storage;

import com.gamenext.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class S3CompatibleStorageProviderTest {

    private final S3CompatibleStorageProvider provider = new S3CompatibleStorageProvider();

    @Test
    void sigV4AuthorizationIsDeterministicAndWellFormed() {
        String payloadHash = S3CompatibleStorageProvider.sha256Hex("png-bytes".getBytes(StandardCharsets.UTF_8));
        String auth1 = provider.buildSigV4Authorization(
                "demo.r2.cloudflarestorage.com",
                "/my-bucket/20261230/test.png",
                "image/png",
                payloadHash,
                "20261230T120000Z",
                "20261230",
                "auto",
                "AKIAEXAMPLE",
                "SECRETEXAMPLE"
        );
        String auth2 = provider.buildSigV4Authorization(
                "demo.r2.cloudflarestorage.com",
                "/my-bucket/20261230/test.png",
                "image/png",
                payloadHash,
                "20261230T120000Z",
                "20261230",
                "auto",
                "AKIAEXAMPLE",
                "SECRETEXAMPLE"
        );
        assertEquals(auth1, auth2);
        assertTrue(auth1.startsWith("AWS4-HMAC-SHA256 Credential=AKIAEXAMPLE/20261230/auto/s3/aws4_request"));
        assertTrue(auth1.contains("SignedHeaders=content-type;host;x-amz-content-sha256;x-amz-date"));
        assertTrue(auth1.contains("Signature="));
    }

    @Test
    void blocksSsrfEndpointsAndNonHttps() {
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("http://demo.r2.cloudflarestorage.com"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://127.0.0.1:9000"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://169.254.169.254/latest/meta-data"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://localhost:9000"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://100.64.0.1"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://[::1]:9000"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://[::ffff:127.0.0.1]"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://[fc00::1]"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://2130706433"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("https://0x7f000001"));
        assertThrows(BizException.class, () -> S3CompatibleStorageProvider.assertSafePublicEndpoint("ftp://cdn.example.com"));
    }

    @Test
    void rejectsPathTraversalInBucketAndKey() {
        assertThrows(BizException.class, () -> provider.store(
                "https://93.184.216.34", "../bad", "auto", "ak", "sk", "",
                "a.png", new byte[]{1, 2}, "image/png"
        ));
        assertThrows(BizException.class, () -> provider.store(
                "https://93.184.216.34", "valid-bucket", "auto", "ak", "sk", "",
                "../../etc/passwd", new byte[]{1, 2}, "image/png"
        ));
    }
}
