package com.fitai.ai.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitai.config.EmbeddingProperties;
import com.fitai.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OpenAI-compatible Embedding 客户端。
 * 支持单条（query）与批量（chunks）Embedding；维度可配置或首次调用时探测。
 */
@Slf4j
@Service
public class EmbeddingService {

    private final EmbeddingProperties properties;
    private final RestClient restClient;
    private volatile Integer cachedDimension;

    public EmbeddingService(EmbeddingProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.baseUrl(properties.getBaseUrl()).build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public List<Float> embedText(String text) {
        return embedTexts(List.of(text)).get(0);
    }

    public List<List<Float>> embedTexts(List<String> texts) {
        requireConfigured();
        List<List<Float>> all = new ArrayList<>();
        List<String> batch = new ArrayList<>();
        for (String text : texts) {
            batch.add(text);
            if (batch.size() >= properties.getBatchSize()) {
                all.addAll(callEmbedding(batch));
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            all.addAll(callEmbedding(batch));
        }
        return all;
    }

    public int getDimension() {
        Integer dimension = cachedDimension;
        if (dimension == null) {
            synchronized (this) {
                dimension = cachedDimension;
                if (dimension == null) {
                    dimension = embedText("dimension-probe").size();
                    cachedDimension = dimension;
                }
            }
        }
        return dimension;
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new BusinessException(40005,
                    "未配置 Embedding 服务，请在 .env 中配置 EMBEDDING_BASE_URL / EMBEDDING_API_KEY / EMBEDDING_MODEL");
        }
    }

    private List<List<Float>> callEmbedding(List<String> inputs) {
        Map<String, Object> body = Map.of("model", properties.getModel(), "input", inputs);
        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/embeddings")
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new BusinessException(40102, "Embedding API Key 无效（401）");
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new BusinessException(42901, "Embedding API 请求被限流（429），请稍后重试");
        } catch (HttpClientErrorException e) {
            throw new BusinessException(40009, "Embedding API 请求失败（HTTP " + e.getStatusCode().value() + "）");
        } catch (HttpServerErrorException e) {
            throw new BusinessException(50201, "Embedding API 服务异常（HTTP " + e.getStatusCode().value() + "）");
        } catch (ResourceAccessException e) {
            throw new BusinessException(50401, "Embedding API 请求超时或连接失败: " + e.getMessage());
        }
        return parseResponse(response, inputs.size());
    }

    private List<List<Float>> parseResponse(JsonNode response, int expectedCount) {
        if (response == null || !response.has("data") || !response.get("data").isArray()) {
            throw new BusinessException(50202, "Embedding API 返回格式异常：缺少 data 数组");
        }
        JsonNode data = response.get("data");
        if (data.size() != expectedCount) {
            throw new BusinessException(50202,
                    "Embedding API 返回数量异常：期望 " + expectedCount + "，实际 " + data.size());
        }
        List<List<Float>> vectors = new ArrayList<>(data.size());
        for (JsonNode item : data) {
            JsonNode embedding = item.get("embedding");
            if (embedding == null || !embedding.isArray()) {
                throw new BusinessException(50202, "Embedding API 返回格式异常：缺少 embedding 数组");
            }
            List<Float> vector = new ArrayList<>(embedding.size());
            for (JsonNode value : embedding) {
                if (!value.isNumber()) {
                    throw new BusinessException(50202, "Embedding 向量包含非数字元素");
                }
                vector.add((float) value.asDouble());
            }
            validateDimension(vector.size());
            vectors.add(vector);
        }
        return vectors;
    }

    private void validateDimension(int size) {
        Integer configured = properties.getDimension();
        if (configured != null && configured > 0) {
            if (size != configured) {
                throw new BusinessException(50002,
                        "Embedding 维度异常：配置为 " + configured + "，实际返回 " + size
                                + "，请检查 EMBEDDING_DIMENSION 与模型是否匹配");
            }
            return;
        }
        Integer expected = cachedDimension;
        if (expected != null && expected != size) {
            throw new BusinessException(50002,
                    "Embedding 维度异常：首次返回 " + expected + "，本次返回 " + size);
        }
        if (expected == null) {
            cachedDimension = size;
        }
    }
}
