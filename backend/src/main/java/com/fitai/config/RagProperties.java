package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    /** 检索返回 Top K */
    private int topK = 5;

    /** 相似度阈值 */
    private double scoreThreshold = 0.6;

    /** 进入 Prompt 的最大 Chunk 数 */
    private int maxContextChunks = 5;

    /** 上下文最大字符数 */
    private int maxContextChars = 12000;

    /** 带入 Prompt 的最近消息数 */
    private int conversationHistorySize = 10;

    /** 单条消息最大字符数（超长截断） */
    private int maxMessageChars = 4000;
}
