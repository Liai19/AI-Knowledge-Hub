package com.fitai.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitai.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Qdrant Collection 初始化：不存在则创建；已存在则校验维度与距离算法，不匹配时明确报错，绝不静默重建。
 */
@Slf4j
@RequiredArgsConstructor
public class QdrantCollectionInitializer {

    private final RestClient restClient;

    public void ensure(QdrantProperties properties, int dimension) {
        String name = properties.getCollection();
        JsonNode collection = findCollection(name);
        if (collection == null) {
            createCollection(name, dimension, properties.getDistance());
            log.info("创建 Qdrant Collection: name={}, dimension={}, distance={}",
                    name, dimension, properties.getDistance());
            return;
        }
        JsonNode vectors = collection.path("config").path("params").path("vectors");
        int actualSize = vectors.path("size").asInt(-1);
        String actualDistance = vectors.path("distance").asText("");
        if (actualSize != dimension) {
            throw new BusinessException(50002,
                    "Qdrant Collection 维度不匹配：collection=" + name + " 现有 " + actualSize
                            + "，Embedding 实际 " + dimension
                            + "。请删除该 Collection 后重新初始化，或调整 EMBEDDING_DIMENSION");
        }
        if (!properties.getDistance().equalsIgnoreCase(actualDistance)) {
            throw new BusinessException(50002,
                    "Qdrant Collection 距离算法不匹配：现有 " + actualDistance
                            + "，配置 " + properties.getDistance());
        }
    }

    private JsonNode findCollection(String name) {
        try {
            JsonNode body = restClient.get()
                    .uri("/collections/{name}", name)
                    .retrieve()
                    .body(JsonNode.class);
            return body == null ? null : body.path("result");
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        }
    }

    private void createCollection(String name, int dimension, String distance) {
        Map<String, Object> body = Map.of(
                "vectors", Map.of("size", dimension, "distance", distance));
        restClient.put()
                .uri("/collections/{name}", name)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}
