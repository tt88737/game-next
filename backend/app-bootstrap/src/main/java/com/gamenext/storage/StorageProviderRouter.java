package com.gamenext.storage;

import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class StorageProviderRouter implements StorageProvider {

    private final SysConfigQueryApi sysConfigQueryApi;
    private final LocalStorageProvider localStorageProvider;
    private final S3CompatibleStorageProvider s3CompatibleStorageProvider;

    @Override
    public String store(String objectKey, byte[] bytes, String contentType) {
        String provider = sysConfigQueryApi.getString("storage_provider", "LOCAL").trim().toUpperCase();
        if ("S3".equals(provider)) {
            String endpoint = sysConfigQueryApi.getString("storage_s3_endpoint", "");
            String bucket = sysConfigQueryApi.getString("storage_s3_bucket", "");
            String region = sysConfigQueryApi.getString("storage_s3_region", "auto");
            String accessKey = sysConfigQueryApi.getString("storage_s3_access_key", "");
            String secretKey = sysConfigQueryApi.getString("storage_s3_secret_key", "");
            String cdnBaseUrl = sysConfigQueryApi.getString("storage_cdn_base_url", "");
            if (!StringUtils.hasText(endpoint) || !StringUtils.hasText(bucket)
                    || !StringUtils.hasText(accessKey) || !StringUtils.hasText(secretKey)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "已启用 S3 云存储，但端点/Bucket/密钥未配置完整");
            }
            return s3CompatibleStorageProvider.store(
                    endpoint, bucket, region, accessKey, secretKey, cdnBaseUrl, objectKey, bytes, contentType
            );
        }
        return localStorageProvider.store(objectKey, bytes, contentType);
    }
}
