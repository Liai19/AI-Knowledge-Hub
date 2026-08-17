package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.upload")
public class UploadProperties {

    /** 上传文件保存目录（相对后端工作目录，可用环境变量 UPLOAD_DIR 覆盖） */
    private String dir = "uploads/documents";

    /** 单文件大小上限（MB），用环境变量 UPLOAD_MAX_SIZE_MB 覆盖 */
    private long maxSizeMb = 20;
}
