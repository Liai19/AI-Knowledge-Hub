package com.fitai.vector;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.embedding.EmbeddingService;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class QdrantServiceTest {

    private QdrantProperties properties;
    private MockRestServiceServer server;
    private QdrantService qdrantService;

    @BeforeEach
    void setUp() {
        properties = new QdrantProperties();
        properties.setUrl("http://qdrant.test");
        properties.setCollection("test_collection");
        properties.setDistance("Cosine");
        EmbeddingService embeddingService = mock(EmbeddingService.class);
        when(embeddingService.getDimension()).thenReturn(3);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        qdrantService = new QdrantService(properties, embeddingService, builder, new ObjectMapper());
    }

    @Test
    void ensureCollectionCreatesWhenMissing() {
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess("{\"result\":true}", MediaType.APPLICATION_JSON));

        qdrantService.ensureCollection();
        server.verify();
    }

    @Test
    void ensureCollectionOkWhenExistsAndDimensionMatches() {
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"result\":{\"status\":\"green\",\"config\":{\"params\":{\"vectors\":{\"size\":3,\"distance\":\"Cosine\"}}}}}",
                        MediaType.APPLICATION_JSON));

        qdrantService.ensureCollection();
        server.verify();
    }

    @Test
    void ensureCollectionRejectsDimensionMismatch() {
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"result\":{\"status\":\"green\",\"config\":{\"params\":{\"vectors\":{\"size\":4,\"distance\":\"Cosine\"}}}}}",
                        MediaType.APPLICATION_JSON));

        BusinessException e = assertThrows(BusinessException.class, () -> qdrantService.ensureCollection());
        assertEquals(50002, e.getCode());
    }

    @Test
    void upsertPointsSendsUpsertRequest() {
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"result\":{\"status\":\"green\",\"config\":{\"params\":{\"vectors\":{\"size\":3,\"distance\":\"Cosine\"}}}}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://qdrant.test/collections/test_collection/points?wait=true"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.points.length()").value(1))
                .andExpect(jsonPath("$.points[0].id").value("chunk-1"))
                .andExpect(jsonPath("$.points[0].payload.documentName").value("员工手册.pdf"))
                .andRespond(withSuccess("{\"result\":{\"status\":\"completed\"}}", MediaType.APPLICATION_JSON));

        qdrantService.upsertPoints(List.of(new VectorPoint(
                "chunk-1",
                List.of(0.1f, 0.2f, 0.3f),
                Map.of("documentName", "员工手册.pdf", "documentId", 10L))));
        server.verify();
    }

    @Test
    void deleteByDocumentIdSendsFilteredDelete() {
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"result\":{\"status\":\"green\",\"config\":{\"params\":{\"vectors\":{\"size\":3,\"distance\":\"Cosine\"}}}}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://qdrant.test/collections/test_collection/points/delete?wait=true"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.filter.must[0].key").value("documentId"))
                .andExpect(jsonPath("$.filter.must[0].match.value").value(10))
                .andRespond(withSuccess("{\"result\":{\"status\":\"completed\"}}", MediaType.APPLICATION_JSON));

        qdrantService.deleteByDocumentId(10L);
        server.verify();
    }

    @Test
    void searchParsesHitsWithPayload() {
        server.expect(requestTo("http://qdrant.test/collections/test_collection"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"result\":{\"status\":\"green\",\"config\":{\"params\":{\"vectors\":{\"size\":3,\"distance\":\"Cosine\"}}}}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://qdrant.test/collections/test_collection/points/search"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"result\":[{\"id\":\"chunk-uuid\",\"score\":0.86,"
                                + "\"payload\":{\"documentId\":10,\"documentName\":\"员工手册.pdf\","
                                + "\"knowledgeBaseId\":1,\"chunkIndex\":5,\"pageNumber\":2,\"content\":\"年假内容\"}}]}",
                        MediaType.APPLICATION_JSON));

        List<QdrantHit> hits = qdrantService.search(List.of(0.1f, 0.2f, 0.3f), 1L, 5);
        assertEquals(1, hits.size());
        assertEquals("chunk-uuid", hits.get(0).id());
        assertEquals(0.86, hits.get(0).score(), 0.0001);
        assertEquals("员工手册.pdf", hits.get(0).payload().get("documentName"));
        server.verify();
    }
}
