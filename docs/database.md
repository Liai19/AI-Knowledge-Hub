# 数据库设计（MySQL 8）

库名：`ai_knowledge_hub`，字符集 `utf8mb4`，引擎 InnoDB。完整 DDL 见 `sql/schema.sql`。

## 表关系

```text
users 1─N knowledge_bases 1─N documents 1─N document_chunks
users 1─N conversations 1─N conversation_messages
users 1─N ai_call_logs N─1 conversations
```

## 表结构说明

### users（用户）
- 主键 `id`；唯一键 `uk_username`；`password_hash` 存 BCrypt 哈希（绝不存明文）
- `role`：USER / ADMIN；`status`：1 正常 / 0 禁用
- 索引：`idx_email`、`idx_role`

### knowledge_bases（知识库）
- `owner_id` 外键 → users（ON DELETE CASCADE），索引 `idx_owner_id`
- `status`：1 启用 / 0 禁用；`name` 非空 ≤100，`description` 可空

### documents（文档）
- `knowledge_base_id` → knowledge_bases，`owner_id` → users，均级联删除
- `original_name` 原始文件名；`stored_name` UUID 存储名；`file_path` 相对路径
- `status`：PENDING / PROCESSING / READY / FAILED；`chunk_count`；`error_message`
- 索引：`idx_kb_id`、`idx_owner_id`、`idx_status`

### document_chunks（文档切片）
- `chunk_id`（UUID）预留为 Qdrant Point ID；`document_id`、`knowledge_base_id` 外键级联
- `chunk_index`、`page_number`、`content`
- 向量同步状态：`vector_status`（PENDING / INDEXING / INDEXED / FAILED）、
  `vector_error`、`vector_updated_at`；MySQL 不保存向量数组
- 索引：联合唯一 `uk_doc_chunk(document_id, chunk_index)`、`idx_kb_id`、`idx_vector_status`

### conversations（会话）
- `user_id` → users 级联；`knowledge_base_id` 可空（SET NULL）；`title`

### conversation_messages（会话消息）
- `conversation_id` → conversations 级联；`role`：USER / ASSISTANT / TOOL
- `content` MEDIUMTEXT；`metadata` JSON（引用来源 / 工具调用信息）
- 索引：`idx_conversation_id`

### ai_call_logs（AI 调用日志）
- `user_id`、`conversation_id` 可空外键（SET NULL）
- `request_type`：CHAT / RAG_CHAT / TOOL_CHAT / AGENT；`tool_count`、`agent_steps`、`workflow_intent`
- token 字段可空：API 未返回 usage 时存 NULL，不伪造
- 索引：`idx_user_id`、`idx_created_at`、`idx_request_type`

## 一致性说明

- 删除文档：先删 Qdrant Points → 再删 MySQL Chunk → Document → 磁盘文件（失败回滚）
- MySQL 的 `vector_status=INDEXED` 是“已同步 Qdrant”的唯一事实来源
