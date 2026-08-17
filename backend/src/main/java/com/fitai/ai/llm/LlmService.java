package com.fitai.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitai.config.LlmProperties;
import com.fitai.exception.BusinessException;
import com.fitai.ai.tool.ToolDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI-compatible LLM 客户端（DeepSeek /chat/completions）。
 * 异常统一转换为业务错误码，绝不把原始错误直接返回前端。
 */
@Slf4j
@Service
public class LlmService {

    private final LlmProperties properties;
    private final RestClient restClient;

    public LlmService(LlmProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.baseUrl(properties.getBaseUrl()).build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String model() {
        return properties.getModel();
    }

    public LlmChatResult chat(List<ChatMessage> messages) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("messages", messages.stream().map(this::toLlmMessage).toList());
        return callChat(body);
    }

    public LlmChatResult chatWithTools(List<ChatMessage> messages, List<ToolDefinition> tools) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("messages", messages.stream().map(this::toLlmMessage).toList());
        body.put("tools", tools.stream().map(ToolDefinition::toFunctionSchema).toList());
        return callChat(body);
    }

    private LlmChatResult callChat(Map<String, Object> body) {
        requireConfigured();
        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new BusinessException(40102, "LLM API Key 无效（401）");
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new BusinessException(42901, "LLM API 请求被限流（429），请稍后重试");
        } catch (HttpClientErrorException e) {
            throw new BusinessException(40009, "LLM API 请求失败（HTTP " + e.getStatusCode().value() + "）");
        } catch (HttpServerErrorException e) {
            throw new BusinessException(50201, "LLM API 服务异常（HTTP " + e.getStatusCode().value() + "）");
        } catch (ResourceAccessException e) {
            throw new BusinessException(50401, "LLM API 请求超时或连接失败");
        }
        return parseResponse(response);
    }

    private Map<String, Object> toLlmMessage(ChatMessage message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("role", message.role());
        if (message.content() != null) {
            map.put("content", message.content());
        }
        if (message.toolCalls() != null && !message.toolCalls().isEmpty()) {
            map.put("tool_calls", message.toolCalls().stream()
                    .map(toolCall -> Map.of(
                            "id", toolCall.id(),
                            "type", "function",
                            "function", Map.of(
                                    "name", toolCall.name(),
                                    "arguments", toolCall.arguments())))
                    .toList());
        }
        if (message.toolCallId() != null) {
            map.put("tool_call_id", message.toolCallId());
        }
        return map;
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new BusinessException(40005,
                    "未配置 LLM 服务，请在 .env 中配置 LLM_BASE_URL / LLM_API_KEY / LLM_MODEL");
        }
    }

    private LlmChatResult parseResponse(JsonNode response) {
        if (response == null || !response.has("choices") || !response.get("choices").isArray()
                || response.get("choices").isEmpty()) {
            throw new BusinessException(50202, "LLM API 返回格式异常：缺少 choices");
        }
        JsonNode first = response.get("choices").get(0);
        if (!first.hasNonNull("message")) {
            throw new BusinessException(50202, "LLM API 返回格式异常：缺少 message");
        }
        JsonNode message = first.get("message");
        String content = message.path("content").isNull() ? null : message.path("content").asText();
        List<LlmToolCall> toolCalls = null;
        JsonNode calls = message.path("tool_calls");
        if (calls.isArray() && !calls.isEmpty()) {
            toolCalls = new ArrayList<>();
            for (JsonNode call : calls) {
                toolCalls.add(new LlmToolCall(
                        call.path("id").asText(""),
                        call.path("function").path("name").asText(""),
                        call.path("function").path("arguments").asText("{}")));
            }
        }
        if (content == null && (toolCalls == null || toolCalls.isEmpty())) {
            throw new BusinessException(50202, "LLM API 返回格式异常：缺少 content 或 tool_calls");
        }
        JsonNode usage = response.path("usage");
        Integer promptTokens = usage.hasNonNull("prompt_tokens") ? usage.get("prompt_tokens").asInt() : null;
        Integer completionTokens = usage.hasNonNull("completion_tokens") ? usage.get("completion_tokens").asInt() : null;
        Integer totalTokens = usage.hasNonNull("total_tokens") ? usage.get("total_tokens").asInt() : null;
        return new LlmChatResult(content, toolCalls, promptTokens, completionTokens, totalTokens);
    }
}
