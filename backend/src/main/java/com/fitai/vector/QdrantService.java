package com.fitai.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.embedding.EmbeddingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Qdrant REST 客户端：Collection 初始化、Point upsert / delete / search。
 * Controller 不允许直接使用本类，必须经过 Service 层（索引 / 搜索）。
 */
@Slf4j
@Service
public class QdrantService {

    private final QdrantProperties properties;
    private final EmbeddingService embeddingService;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final QdrantCollectionInitializer collectionInitializer;
    private volatile boolean collectionReady = false;

    public QdrantService(QdrantProperties properties,
                         EmbeddingService embeddingService,
                         RestClient.Builder restClientBuilder,
                         ObjectMapper objectMapper) {
        this.properties = properties;
        this.embeddingService = embeddingService;
        this.restClient = restClientBuilder.baseUrl(properties.getUrl()).build();
        this.objectMapper = objectMapper;
        this.collectionInitializer = new QdrantCollectionInitializer(this.restClient);
    }

    public void ensureCollection() {
        if (collectionReady) {
            return;
        }
        synchronized (this) {
            if (collectionReady) {
                return;
            }
            int dimension = embeddingService.getDimension();
            collectionInitializer.ensure(properties, dimension);
            collectionReady = true;
        }
    }

    public void upsertPoints(List<VectorPoint> points) {
        if (points.isEmpty()) {
            return;
        }
        ensureCollection();
        List<Map<String, Object>> qdrantPoints = points.stream()
                .map(p -> {
                    Map<String, Object> point = new LinkedHashMap<>();
                    point.put("id", p.id());
                    point.put("vector", p.vector());
                    point.put("payload", p.payload());
                    return point;
                })
                .toList();
        Map<String, Object> body = Map.of("points", qdrantPoints);
        restClient.put()
                .uri("/collections/{name}/points?wait=true", properties.getCollection())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    public void deleteByDocumentId(Long documentId) {
        ensureCollection();
        Map<String, Object> filter = Map.of(
                "must", List.of(Map.of("key", "documentId", "match", Map.of("value", documentId))));
        restClient.post()
                .uri("/collections/{name}/points/delete?wait=true", properties.getCollection())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("filter", filter))
                .retrieve()
                .toBodilessEntity();
    }

    public List<QdrantHit> search(List<Float> vector, Long knowledgeBaseId, int limit) {
        ensureCollection();
        Map<String, Object> filter = Map.of(
                "must", List.of(Map.of("key", "knowledgeBaseId", "match", Map.of("value", knowledgeBaseId))));
        Map<String, Object> body = Map.of(
                "vector", vector,
                "limit", limit,
                "with_payload", true,
                "filter", filter);
        JsonNode response = restClient.post()
                .uri("/collections/{name}/points/search", properties.getCollection())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        List<QdrantHit> hits = new ArrayList<>();
        for (JsonNode node : response.path("result")) {
            Map<String, Object> payload = objectMapper.convertValue(node.path("payload"), Map.class);
            hits.add(new QdrantHit(node.path("id").asText(), node.path("score").asDouble(), payload));
        }
        return hits;
    }
}
