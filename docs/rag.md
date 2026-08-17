# RAG（检索增强生成）

## 文档处理链

```text
Document（PDF/TXT/MD）
  ↓ DocumentParser（PDFBox / 文本读取）
Chunk（SentenceAwareChunkStrategy：chunkSize=1000 / overlap=150，句子边界切分）
  ↓ Embedding（Qwen3-Embedding-0.6B，1024 维，批量 API）
Qdrant（Collection fitai_knowledge_chunks，Cosine，payload 携带元数据）
```

## 检索链

```text
用户问题
  ↓ 权限校验（403）
  ↓ Query Embedding
  ↓ Qdrant 相似度搜索（knowledgeBaseId filter）
  ↓ Score >= threshold（默认 0.6）→ Top K（默认 5）
  ↓ RagContextBuilder 构造上下文（maxContextChunks / maxContextChars）
  ↓ PromptService 组装（System + 历史 + Context + 问题）
  ↓ DeepSeek
  ↓ 答案 + Citation（引用由后端基于检索结果生成）
```

## 防幻觉

- System Prompt 明确：只能依据上下文回答、禁止编造、信息不足时明确说明
- 检索结果为空时后端直接返回提示，不调用 LLM
- 引用来源由 Qdrant 命中结果生成，不解析 LLM 输出中的页码

## 向量一致性

- `vector_status` 记录每个 Chunk 的同步状态；重复索引只处理未 INDEXED 的 Chunk
- 删除文档时先删 Qdrant Points 再删 MySQL，失败回滚，避免孤儿向量
