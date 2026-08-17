package com.fitai.mapper;

import com.fitai.entity.Document;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface DocumentMapper {

    int insert(Document document);

    int updateStatus(Document document);

    int deleteById(Long id);

    int deleteByKnowledgeBaseId(Long knowledgeBaseId);

    Document findById(Long id);

    List<Document> findByKnowledgeBaseId(Long knowledgeBaseId);

    int countByOwnerId(Long ownerId);

    int countByKnowledgeBaseId(Long knowledgeBaseId);

    List<Document> findRecentByOwnerId(@Param("ownerId") Long ownerId, @Param("limit") int limit);

    @Delete("DELETE FROM documents")
    int deleteAll();
}
