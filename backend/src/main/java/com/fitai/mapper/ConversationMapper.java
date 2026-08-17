package com.fitai.mapper;

import com.fitai.entity.Conversation;
import com.fitai.vo.ConversationVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ConversationMapper {

    int insert(Conversation conversation);

    Conversation findById(Long id);

    ConversationVO findVOById(Long id);

    List<ConversationVO> findVOByOwnerId(Long userId);

    int deleteById(Long id);

    @Delete("DELETE FROM conversations")
    int deleteAll();
}
