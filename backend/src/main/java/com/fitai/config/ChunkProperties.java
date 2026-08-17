package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.chunk")
public class ChunkProperties {

    /** Chunk 目标大小（字符数） */
    private int size = 1000;

    /** Chunk 重叠长度（字符数），必须小于 size */
    private int overlap = 150;
}
