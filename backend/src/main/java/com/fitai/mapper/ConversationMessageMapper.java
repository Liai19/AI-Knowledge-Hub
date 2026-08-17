package com.fitai.mapper;

import com.fitai.entity.ConversationMessage;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ConversationMessageMapper {

    int insert(ConversationMessage message);

    List<ConversationMessage> findByConversationId(Long conversationId);

    List<ConversationMessage> findRecent(@Param("conversationId") Long conversationId, @Param("limit") int limit);

    int countByConversationId(Long conversationId);

    int deleteByConversationId(Long conversationId);

    @Delete("DELETE FROM conversation_messages")
    int deleteAll();
}
