package com.fitai.service;

import com.fitai.dto.ConversationCreateRequest;
import com.fitai.entity.Conversation;
import com.fitai.entity.ConversationMessage;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.ConversationMapper;
import com.fitai.mapper.ConversationMessageMapper;
import com.fitai.security.SecurityUtils;
import com.fitai.vo.ConversationVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ConversationService {

    private final ConversationMapper conversationMapper;
    private final ConversationMessageMapper messageMapper;

    public ConversationVO create(ConversationCreateRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        Conversation conversation = new Conversation();
        conversation.setUserId(userId);
        conversation.setTitle(request.getTitle() == null || request.getTitle().isBlank()
                ? "新会话" : request.getTitle());
        conversation.setKnowledgeBaseId(request.getKnowledgeBaseId());
        conversationMapper.insert(conversation);
        return conversationMapper.findVOById(conversation.getId());
    }

    public List<ConversationVO> list() {
        return conversationMapper.findVOByOwnerId(SecurityUtils.requireCurrentUserId());
    }

    public ConversationVO get(Long id) {
        return conversationMapper.findVOById(requireOwned(id).getId());
    }

    @Transactional
    public void delete(Long id) {
        requireOwned(id);
        messageMapper.deleteByConversationId(id);
        conversationMapper.deleteById(id);
    }

    public List<ConversationMessage> messages(Long id) {
        requireOwned(id);
        return messageMapper.findByConversationId(id);
    }

    public Conversation requireOwned(Long id) {
        Conversation conversation = conversationMapper.findById(id);
        if (conversation == null) {
            throw new BusinessException(40402, "会话不存在");
        }
        if (!conversation.getUserId().equals(SecurityUtils.requireCurrentUserId())) {
            throw new BusinessException(40303, "无权访问该会话");
        }
        return conversation;
    }
}
