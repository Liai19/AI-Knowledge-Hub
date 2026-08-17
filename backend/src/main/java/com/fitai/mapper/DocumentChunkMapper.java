package com.fitai.mapper;

import com.fitai.entity.DocumentChunk;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface DocumentChunkMapper {

    int insert(DocumentChunk chunk);

    List<DocumentChunk> findByDocumentId(Long documentId);

    int countByDocumentId(Long documentId);

    int countByOwnerId(Long ownerId);

    int countByKnowledgeBaseId(Long knowledgeBaseId);

    int countByKnowledgeBaseAndVectorStatus(@Param("knowledgeBaseId") Long knowledgeBaseId,
                                            @Param("status") String status);

    int countByOwnerAndVectorStatus(@Param("ownerId") Long ownerId, @Param("status") String status);

    int updateVectorStatus(DocumentChunk chunk);

    int resetVectorStatusByDocumentId(Long documentId);

    com.fitai.vo.VectorStatsVO vectorStatsByDocumentId(Long documentId);

    int deleteByDocumentId(Long documentId);

    int deleteByKnowledgeBaseId(Long knowledgeBaseId);

    @Delete("DELETE FROM document_chunks")
    int deleteAll();
}
