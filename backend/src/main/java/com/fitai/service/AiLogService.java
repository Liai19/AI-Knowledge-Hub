package com.fitai.service;

import com.fitai.entity.AiCallLog;
import com.fitai.mapper.AiCallLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 调用日志独立事务保存：即使外层 RAG 事务因 LLM 失败回滚，失败日志也必须落库。
 */
@Service
@RequiredArgsConstructor
public class AiLogService {

    private final AiCallLogMapper aiCallLogMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AiCallLog log) {
        aiCallLogMapper.insert(log);
    }
}
