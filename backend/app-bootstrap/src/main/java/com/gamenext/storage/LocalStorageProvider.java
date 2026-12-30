package com.gamenext.storage;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Slf4j
@Component
public class LocalStorageProvider implements StorageProvider {

    @Value("${game-next.upload.dir:uploads}")
    private String uploadDir;

    @Override
    public String store(String objectKey, byte[] bytes, String contentType) {
        Path baseDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path targetFile = baseDir.resolve(objectKey).normalize();
        if (!targetFile.startsWith(baseDir)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法文件路径");
        }
        try {
            if (targetFile.getParent() != null) {
                Files.createDirectories(targetFile.getParent());
            }
            Files.write(targetFile, bytes);
        } catch (IOException ex) {
            log.error("本地文件保存失败: path={}", targetFile, ex);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "文件保存失败，请稍后重试");
        }
        return "/uploads/" + objectKey.replace("\\", "/");
    }
}
