package com.fitai.ai.embedding;

import com.fitai.config.EmbeddingProperties;
import com.fitai.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EmbeddingServiceTest {

    private EmbeddingProperties properties;
    private MockRestServiceServer server;
    private EmbeddingService service;

    @BeforeEach
    void setUp() {
        properties = new EmbeddingProperties();
        properties.setBaseUrl("http://embedding.test");
        properties.setApiKey("test-key");
        properties.setModel("text-embedding-test");
        properties.setBatchSize(2);
        properties.setDimension(0);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new EmbeddingService(properties, builder);
    }

    @Test
    void embedTextReturnsVectorAndProbesDimension() {
        server.expect(requestTo("http://embedding.test/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(jsonResponse(List.of(List.of(0.1, 0.2, 0.3))), MediaType.APPLICATION_JSON));

        List<Float> vector = service.embedText("hello");
        assertEquals(3, vector.size());
        assertEquals(3, service.getDimension());
        server.verify();
    }

    @Test
    void embedTextsSplitsIntoBatches() {
        server.expect(requestTo("http://embedding.test/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(jsonResponse(List.of(List.of(0.1), List.of(0.2))), MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://embedding.test/embeddings"))
                .andRespond(withSuccess(jsonResponse(List.of(List.of(0.3))), MediaType.APPLICATION_JSON));

        List<List<Float>> vectors = service.embedTexts(List.of("a", "b", "c"));
        assertEquals(3, vectors.size());
        server.verify();
    }

    @Test
    void unauthorizedApiKeyReturns40102() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        BusinessException e = assertThrows(BusinessException.class, () -> service.embedText("x"));
        assertEquals(40102, e.getCode());
    }

    @Test
    void rateLimitReturns42901() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        BusinessException e = assertThrows(BusinessException.class, () -> service.embedText("x"));
        assertEquals(42901, e.getCode());
    }

    @Test
    void serverErrorReturns50201() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        BusinessException e = assertThrows(BusinessException.class, () -> service.embedText("x"));
        assertEquals(50201, e.getCode());
    }

    @Test
    void malformedResponseReturns50202() {
        server.expect(anything()).andRespond(withSuccess("{\"data\":\"oops\"}", MediaType.APPLICATION_JSON));

        BusinessException e = assertThrows(BusinessException.class, () -> service.embedText("x"));
        assertEquals(50202, e.getCode());
    }

    @Test
    void dimensionMismatchReturns50002() {
        properties.setDimension(3);
        server.expect(anything())
                .andRespond(withSuccess(jsonResponse(List.of(List.of(0.1, 0.2, 0.3, 0.4))), MediaType.APPLICATION_JSON));

        BusinessException e = assertThrows(BusinessException.class, () -> service.embedText("x"));
        assertEquals(50002, e.getCode());
    }

    @Test
    void notConfiguredReturns40005() {
        properties.setApiKey("");
        assertFalse(service.isConfigured());

        BusinessException e = assertThrows(BusinessException.class, () -> service.embedText("x"));
        assertEquals(40005, e.getCode());
    }

    private String jsonResponse(List<List<Double>> vectors) {
        StringBuilder sb = new StringBuilder("{\"data\":[");
        for (int i = 0; i < vectors.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{\"index\":").append(i).append(",\"embedding\":[");
            List<Double> vector = vectors.get(i);
            for (int j = 0; j < vector.size(); j++) {
                if (j > 0) {
                    sb.append(",");
                }
                sb.append(vector.get(j));
            }
            sb.append("]}");
        }
        return sb.append("]}").toString();
    }
}
