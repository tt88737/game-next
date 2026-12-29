package com.gamenext.controller;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@RestController
public class UploadController {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "jpeg", "webp", "gif");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.BASIC_ISO_DATE;

    @Value("${game-next.upload.dir:uploads}")
    private String uploadDir;

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/common/upload")
    public Result<Map<String, String>> adminUpload(@RequestParam("file") MultipartFile file) {
        return Result.ok(Map.of("url", storeImage(file)));
    }

    @PreAuthorize("hasRole('H5')")
    @PostMapping("/api/v1/h5/common/upload")
    public Result<Map<String, String>> h5Upload(@RequestParam("file") MultipartFile file) {
        return Result.ok(Map.of("url", storeImage(file)));
    }

    private String storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "上传文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BizException(ErrorCode.PARAM_ERROR, "上传图片大小不能超过 5MB");
        }

        String originalFilename = file.getOriginalFilename();
        String ext = extractExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅支持 png/jpg/jpeg/webp/gif 格式图片");
        }

        String contentType = file.getContentType();
        if (StringUtils.hasText(contentType) && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法图片类型");
        }

        String dateFolder = LocalDate.now(ZoneOffset.UTC).format(DATE_FORMATTER);
        String newFileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;

        Path targetDir = Paths.get(uploadDir, dateFolder).toAbsolutePath().normalize();
        try {
            Files.createDirectories(targetDir);
            Path targetFile = targetDir.resolve(newFileName).normalize();
            if (!targetFile.startsWith(targetDir)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "非法文件路径");
            }
            file.transferTo(targetFile.toFile());
        } catch (IOException ex) {
            log.error("文件保存失败: dir={}, file={}", targetDir, newFileName, ex);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "文件保存失败，请稍后重试");
        }

        return "/uploads/" + dateFolder + "/" + newFileName;
    }

    private String extractExtension(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "";
        }
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIdx + 1).trim().toLowerCase(Locale.ROOT);
    }
}
