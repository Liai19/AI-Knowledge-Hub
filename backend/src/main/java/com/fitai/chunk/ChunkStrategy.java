package com.fitai.chunk;

import java.util.List;

/**
 * Chunk 切分策略接口：后续可以替换为按语义 / 标题结构切分的实现。
 */
public interface ChunkStrategy {

    List<String> split(String text);
}
