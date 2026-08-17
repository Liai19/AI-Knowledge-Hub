package com.fitai.service;

import com.fitai.config.UploadProperties;
import com.fitai.exception.DocumentProcessException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    private final UploadProperties uploadProperties;

    @PostConstruct
    void init() throws IOException {
        Files.createDirectories(uploadDir());
    }

    private Path uploadDir() {
        return Path.of(uploadProperties.getDir()).toAbsolutePath().normalize();
    }

    public String store(MultipartFile file, String storedName) throws IOException {
        Path target = safeResolve(storedName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return uploadDir().relativize(target).toString().replace('\\', '/');
    }

    public Path resolve(String storedName) {
        return safeResolve(storedName);
    }

    public void delete(String storedName) {
        if (storedName == null || storedName.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(safeResolve(storedName));
        } catch (IOException e) {
            log.warn("删除上传文件失败: {} - {}", storedName, e.getMessage());
        }
    }

    private Path safeResolve(String storedName) {
        Path root = uploadDir();
        Path target = root.resolve(storedName).normalize();
        if (!target.startsWith(root)) {
            throw new DocumentProcessException("非法的文件路径");
        }
        return target;
    }
}
