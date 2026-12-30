package com.gamenext.storage;

/**
 * 统一文件对象存储 SPI（支持本地磁盘与 S3 兼容云存储热切换）
 */
public interface StorageProvider {

    /**
     * 存储对象并返回对外可访问的 URL（相对 /uploads/... 或 CDN/S3 https://...）
     */
    String store(String objectKey, byte[] bytes, String contentType);
}
