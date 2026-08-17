package com.fitai.service;

import com.fitai.dto.KnowledgeBaseCreateRequest;
import com.fitai.dto.KnowledgeBaseUpdateRequest;
import com.fitai.entity.KnowledgeBase;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.security.SecurityUtils;
import com.fitai.vo.KnowledgeBaseVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseService {

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final DocumentMapper documentMapper;
    private final DocumentChunkMapper chunkMapper;

    public KnowledgeBaseVO create(KnowledgeBaseCreateRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        KnowledgeBase knowledgeBase = new KnowledgeBase();
        knowledgeBase.setName(request.getName().trim());
        knowledgeBase.setDescription(request.getDescription());
        knowledgeBase.setOwnerId(userId);
        knowledgeBase.setStatus(1);
        knowledgeBaseMapper.insert(knowledgeBase);
        log.info("创建知识库: id={}, ownerId={}", knowledgeBase.getId(), userId);
        return knowledgeBaseMapper.findVOById(knowledgeBase.getId());
    }

    public List<KnowledgeBaseVO> list() {
        return knowledgeBaseMapper.findVOByOwnerId(SecurityUtils.requireCurrentUserId());
    }

    public KnowledgeBaseVO get(Long id) {
        KnowledgeBase knowledgeBase = requireOwned(id);
        return knowledgeBaseMapper.findVOById(knowledgeBase.getId());
    }

    @Transactional
    public KnowledgeBaseVO update(Long id, KnowledgeBaseUpdateRequest request) {
        KnowledgeBase knowledgeBase = requireOwned(id);
        knowledgeBase.setName(request.getName().trim());
        knowledgeBase.setDescription(request.getDescription());
        knowledgeBase.setStatus(request.getStatus());
        knowledgeBaseMapper.update(knowledgeBase);
        return knowledgeBaseMapper.findVOById(knowledgeBase.getId());
    }

    @Transactional
    public void delete(Long id) {
        requireOwned(id);
        // 显式级联删除：chunks -> documents -> knowledge_bases
        chunkMapper.deleteByKnowledgeBaseId(id);
        documentMapper.deleteByKnowledgeBaseId(id);
        knowledgeBaseMapper.deleteById(id);
        log.info("删除知识库: id={}", id);
    }

    /**
     * 资源归属校验：知识库必须存在且属于当前登录用户，否则抛出 404 / 403。
     */
    public KnowledgeBase requireOwned(Long id) {
        KnowledgeBase knowledgeBase = knowledgeBaseMapper.findById(id);
        if (knowledgeBase == null) {
            throw new BusinessException(40402, "知识库不存在");
        }
        Long userId = SecurityUtils.requireCurrentUserId();
        if (!knowledgeBase.getOwnerId().equals(userId)) {
            throw new BusinessException(40301, "无权访问该知识库");
        }
        return knowledgeBase;
    }
}
