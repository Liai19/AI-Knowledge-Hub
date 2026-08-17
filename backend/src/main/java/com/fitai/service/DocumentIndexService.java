package com.fitai.service;

import com.fitai.config.EmbeddingProperties;
import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.entity.Document;
import com.fitai.entity.DocumentChunk;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.vector.QdrantService;
import com.fitai.vector.VectorPoint;
import com.fitai.vo.IndexResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文档向量化索引：
 * - index：仅处理未 INDEXED 的 Chunk（已索引的跳过），失败按批次标记 FAILED + vector_error
 * - reindex：先删除该文档全部 Qdrant Points，重置状态后重新向量化
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIndexService {

    private final DocumentService documentService;
    private final DocumentChunkMapper chunkMapper;
    private final EmbeddingService embeddingService;
    private final QdrantService qdrantService;
    private final EmbeddingProperties embeddingProperties;

    @Transactional
    public IndexResultVO indexDocument(Long documentId) {
        Document document = documentService.getOwned(documentId);
        requireReady(document);

        List<DocumentChunk> chunks = chunkMapper.findByDocumentId(documentId);
        if (chunks.isEmpty()) {
            throw new BusinessException(40007, "文档没有可索引的 Chunk");
        }
        List<DocumentChunk> pending = chunks.stream()
                .filter(chunk -> !"INDEXED".equals(chunk.getVectorStatus()))
                .toList();
        int skipped = chunks.size() - pending.size();
        int indexed = 0;
        int failed = 0;

        int batchSize = embeddingProperties.getBatchSize();
        for (int i = 0; i < pending.size(); i += batchSize) {
            List<DocumentChunk> batch = pending.subList(i, Math.min(i + batchSize, pending.size()));
            try {
                List<List<Float>> vectors = embeddingService.embedTexts(
                        batch.stream().map(DocumentChunk::getContent).toList());
                qdrantService.ensureCollection();
                List<VectorPoint> points = new ArrayList<>(batch.size());
                for (int j = 0; j < batch.size(); j++) {
                    DocumentChunk chunk = batch.get(j);
                    points.add(new VectorPoint(chunk.getChunkId(), vectors.get(j), payload(chunk, document)));
                }
                qdrantService.upsertPoints(points);
                for (DocumentChunk chunk : batch) {
                    markVectorStatus(chunk.getId(), "INDEXED", null);
                }
                indexed += batch.size();
            } catch (Exception e) {
                String error = truncate(e.getMessage(), 1000);
                log.error("Chunk 向量化失败: documentId={}, batch={}, error={}", documentId, i, error);
                for (DocumentChunk chunk : batch) {
                    markVectorStatus(chunk.getId(), "FAILED", error);
                }
                failed += batch.size();
            }
        }
        return IndexResultVO.builder()
                .documentId(documentId)
                .totalChunks(chunks.size())
                .indexed(indexed)
                .skipped(skipped)
                .failed(failed)
                .build();
    }

    @Transactional
    public IndexResultVO reindexDocument(Long documentId) {
        Document document = documentService.getOwned(documentId);
        requireReady(document);
        try {
            qdrantService.deleteByDocumentId(documentId);
        } catch (Exception e) {
            log.error("删除文档旧向量失败: documentId={}, error={}", documentId, e.getMessage());
            throw new BusinessException(50003, "删除文档旧向量失败: " + e.getMessage());
        }
        chunkMapper.resetVectorStatusByDocumentId(documentId);
        return indexDocument(documentId);
    }

    private void requireReady(Document document) {
        if (!"READY".equals(document.getStatus())) {
            throw new BusinessException(40006,
                    "文档状态为 " + document.getStatus() + "，仅 READY 文档可建立索引");
        }
    }

    private Map<String, Object> payload(DocumentChunk chunk, Document document) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("chunkId", chunk.getId());
        payload.put("documentId", document.getId());
        payload.put("knowledgeBaseId", document.getKnowledgeBaseId());
        payload.put("chunkIndex", chunk.getChunkIndex());
        payload.put("pageNumber", chunk.getPageNumber());
        payload.put("content", chunk.getContent());
        payload.put("documentName", document.getOriginalName());
        payload.put("fileType", document.getFileType());
        return payload;
    }

    private void markVectorStatus(Long chunkId, String status, String error) {
        DocumentChunk update = new DocumentChunk();
        update.setId(chunkId);
        update.setVectorStatus(status);
        update.setVectorError(error);
        chunkMapper.updateVectorStatus(update);
    }

    private String truncate(String message, int max) {
        if (message == null) {
            return null;
        }
        return message.length() <= max ? message : message.substring(0, max);
    }
}
