package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "embedding")
public class EmbeddingProperties {

    /** Embedding API 地址，可复用 LLM_BASE_URL */
    private String baseUrl;

    /** Embedding API Key，可复用 LLM_API_KEY */
    private String apiKey;

    /** Embedding 模型名称 */
    private String model;

    /** 向量维度；0 / null 表示未配置，首次调用时通过 API 探测 */
    private Integer dimension = 0;

    /** 单次请求超时（秒） */
    private long timeoutSeconds = 30;

    /** 批量 Embedding 每批文本数 */
    private int batchSize = 20;

    public boolean isConfigured() {
        return notBlank(baseUrl) && notBlank(apiKey) && notBlank(model);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
