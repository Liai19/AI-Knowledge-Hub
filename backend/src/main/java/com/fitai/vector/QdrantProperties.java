package com.fitai.vector;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "qdrant")
public class QdrantProperties {

    private String url = "http://localhost:6333";

    private String collection = "fitai_knowledge_chunks";

    private String distance = "Cosine";
}
