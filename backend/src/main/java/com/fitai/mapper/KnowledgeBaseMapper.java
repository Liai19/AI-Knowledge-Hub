package com.fitai.mapper;

import com.fitai.entity.KnowledgeBase;
import com.fitai.vo.KnowledgeBaseVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface KnowledgeBaseMapper {

    int insert(KnowledgeBase knowledgeBase);

    int update(KnowledgeBase knowledgeBase);

    int deleteById(Long id);

    KnowledgeBase findById(Long id);

    List<KnowledgeBaseVO> findVOByOwnerId(Long ownerId);

    KnowledgeBaseVO findVOById(Long id);

    int countByOwnerId(Long ownerId);

    @Delete("DELETE FROM knowledge_bases")
    int deleteAll();
}
