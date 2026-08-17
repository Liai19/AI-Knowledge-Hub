package com.fitai.ai.llm;

import com.fitai.config.LlmProperties;
import com.fitai.ai.tool.ToolDefinition;
import com.fitai.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LlmServiceTest {

    private LlmProperties properties;
    private MockRestServiceServer server;
    private LlmService service;

    @BeforeEach
    void setUp() {
        properties = new LlmProperties();
        properties.setBaseUrl("http://llm.test");
        properties.setApiKey("test-key");
        properties.setModel("deepseek-test");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new LlmService(properties, builder);
    }

    @Test
    void chatReturnsContentAndUsage() {
        server.expect(requestTo("http://llm.test/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"你好\"}}],"
                                + "\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":50,\"total_tokens\":150}}",
                        MediaType.APPLICATION_JSON));

        LlmChatResult result = service.chat(List.of(new ChatMessage("user", "你好")));
        assertEquals("你好", result.content());
        assertEquals(100, result.promptTokens());
        assertEquals(50, result.completionTokens());
        assertEquals(150, result.totalTokens());
        server.verify();
    }

    @Test
    void unauthorizedReturns40102() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.chat(List.of(new ChatMessage("user", "x"))));
        assertEquals(40102, e.getCode());
    }

    @Test
    void rateLimitReturns42901() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.chat(List.of(new ChatMessage("user", "x"))));
        assertEquals(42901, e.getCode());
    }

    @Test
    void serverErrorReturns50201() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.chat(List.of(new ChatMessage("user", "x"))));
        assertEquals(50201, e.getCode());
    }

    @Test
    void malformedResponseReturns50202() {
        server.expect(anything()).andRespond(withSuccess("{\"error\":\"oops\"}", MediaType.APPLICATION_JSON));
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.chat(List.of(new ChatMessage("user", "x"))));
        assertEquals(50202, e.getCode());
    }

    @Test
    void notConfiguredReturns40005() {
        properties.setApiKey("");
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.chat(List.of(new ChatMessage("user", "x"))));
        assertEquals(40005, e.getCode());
    }

    @Test
    void chatWithToolsParsesToolCalls() {
        server.expect(requestTo("http://llm.test/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.tools.length()").value(1))
                .andExpect(jsonPath("$.tools[0].function.name").value("get_knowledge_base_stats"))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null,\"tool_calls\":["
                                + "{\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"get_knowledge_base_stats\","
                                + "\"arguments\":\"{\\\"knowledgeBaseId\\\":1}\"}}]}}],"
                                + "\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":2,\"total_tokens\":3}}",
                        MediaType.APPLICATION_JSON));

        ToolDefinition tool = ToolDefinition.builder()
                .name("get_knowledge_base_stats")
                .description("统计知识库")
                .parameters(Map.of("type", "object", "properties", Map.of(), "required", List.of()))
                .build();

        LlmChatResult result = service.chatWithTools(
                List.of(new ChatMessage("user", "有多少文档")), List.of(tool));
        assertEquals(1, result.toolCalls().size());
        assertEquals("get_knowledge_base_stats", result.toolCalls().get(0).name());
        assertEquals("{\"knowledgeBaseId\":1}", result.toolCalls().get(0).arguments());
        assertEquals(3, result.totalTokens());
        server.verify();
    }
}
