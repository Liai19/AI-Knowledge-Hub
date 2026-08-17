package com.fitai.service;

import com.fitai.chunk.ChunkStrategy;
import com.fitai.entity.DocumentChunk;
import com.fitai.exception.DocumentProcessException;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.parser.ParsedDocument;
import com.fitai.parser.ParsedPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DocumentChunkService {

    private final DocumentChunkMapper chunkMapper;
    private final ChunkStrategy chunkStrategy;

    /**
     * 按页切分并保存 Chunk，返回 Chunk 总数。
     * chunk_id 使用 UUID，后续 Phase 3 将作为 Qdrant 向量点 ID。
     */
    public int buildChunks(Long documentId, Long knowledgeBaseId, ParsedDocument parsedDocument) {
        List<DocumentChunk> chunks = new ArrayList<>();
        int index = 0;
        for (ParsedPage page : parsedDocument.pages()) {
            for (String text : chunkStrategy.split(page.content())) {
                DocumentChunk chunk = new DocumentChunk();
                chunk.setChunkId(UUID.randomUUID().toString());
                chunk.setDocumentId(documentId);
                chunk.setKnowledgeBaseId(knowledgeBaseId);
                chunk.setChunkIndex(index++);
                chunk.setPageNumber(page.pageNumber());
                chunk.setContent(text);
                chunks.add(chunk);
            }
        }
        if (chunks.isEmpty()) {
            throw new DocumentProcessException("文档解析成功但未生成任何 Chunk");
        }
        for (DocumentChunk chunk : chunks) {
            chunkMapper.insert(chunk);
        }
        return chunks.size();
    }
}
