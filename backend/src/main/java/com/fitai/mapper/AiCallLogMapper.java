package com.fitai.mapper;

import com.fitai.entity.AiCallLog;
import com.fitai.vo.AiLogVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AiCallLogMapper {

    int insert(AiCallLog log);

    int countByUserId(Long userId);

    int countTodayByUserId(Long userId);

    int countByUserIdAndRequestType(@Param("userId") Long userId, @Param("requestType") String requestType);

    int countByUserIdAndSuccess(@Param("userId") Long userId, @Param("success") int success);

    Long sumTotalTokensByUserId(Long userId);

    Double avgLatencyByUserId(Long userId);

    List<AiLogVO> findRecentLogs(@Param("limit") int limit);

    @Delete("DELETE FROM ai_call_logs")
    int deleteAll();
}
