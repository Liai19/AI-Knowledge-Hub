-- ============================================================
-- AI Knowledge Hub 数据库初始化脚本
-- 要求：MySQL 8.0+，utf8mb4，InnoDB
-- 使用方式：
--   1) docker-compose 首次启动时自动执行
--   2) 本地 MySQL：mysql -uroot -p < sql/schema.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS ai_knowledge_hub
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE ai_knowledge_hub;

-- ---------- 用户表 ----------
CREATE TABLE IF NOT EXISTS users (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  username      VARCHAR(50)     NOT NULL COMMENT '登录名',
  password_hash VARCHAR(100)    NOT NULL COMMENT 'BCrypt 密码哈希',
  nickname      VARCHAR(50)     NULL COMMENT '昵称',
  email         VARCHAR(100)    NULL COMMENT '邮箱',
  role          VARCHAR(20)     NOT NULL DEFAULT 'USER' COMMENT '角色：USER / ADMIN',
  status        TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 正常，0 禁用',
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_email (email),
  KEY idx_role (role)
) ENGINE = InnoDB COMMENT = '用户表';

-- ---------- 知识库表 ----------
CREATE TABLE IF NOT EXISTS knowledge_bases (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  name        VARCHAR(100)    NOT NULL COMMENT '知识库名称',
  description VARCHAR(500)    NULL COMMENT '知识库描述',
  owner_id    BIGINT UNSIGNED NOT NULL COMMENT '创建者（用户 ID）',
  status      TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：1 启用，0 禁用',
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_owner_id (owner_id),
  CONSTRAINT fk_kb_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB COMMENT = '知识库表';

-- ---------- 文档表 ----------
CREATE TABLE IF NOT EXISTS documents (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  knowledge_base_id BIGINT UNSIGNED NOT NULL COMMENT '所属知识库',
  owner_id         BIGINT UNSIGNED NOT NULL COMMENT '上传者',
  original_name    VARCHAR(255)    NOT NULL COMMENT '原始文件名',
  stored_name      VARCHAR(255)    NULL COMMENT '存储文件名（UUID + 扩展名）',
  file_path        VARCHAR(500)    NULL COMMENT '文件相对路径',
  file_type        VARCHAR(20)     NULL COMMENT '文件类型：PDF / DOCX / TXT / MD',
  file_size        BIGINT          NULL COMMENT '文件大小（字节）',
  status           VARCHAR(20)     NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING / PROCESSING / READY / FAILED',
  chunk_count      INT             NOT NULL DEFAULT 0 COMMENT '切分后的 Chunk 数量',
  error_message    VARCHAR(1000)   NULL COMMENT '处理失败原因',
  created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '上传时间',
  updated_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_kb_id (knowledge_base_id),
  KEY idx_owner_id (owner_id),
  KEY idx_status (status),
  CONSTRAINT fk_doc_kb FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_bases (id) ON DELETE CASCADE,
  CONSTRAINT fk_doc_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB COMMENT = '文档表';

-- ---------- 文档切片表 ----------
CREATE TABLE IF NOT EXISTS document_chunks (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  chunk_id          VARCHAR(64)     NOT NULL COMMENT 'Qdrant 点 ID',
  document_id       BIGINT UNSIGNED NOT NULL COMMENT '所属文档',
  knowledge_base_id BIGINT UNSIGNED NOT NULL COMMENT '所属知识库',
  content           TEXT            NOT NULL COMMENT '切片文本',
  chunk_index       INT             NOT NULL COMMENT '切片序号（从 0 开始）',
  page_number       INT             NULL COMMENT '页码（如有）',
  vector_status     VARCHAR(20)     NOT NULL DEFAULT 'PENDING' COMMENT '向量状态：PENDING / INDEXING / INDEXED / FAILED',
  vector_error      VARCHAR(1000)   NULL COMMENT '向量化失败原因',
  vector_updated_at DATETIME(3)     NULL COMMENT '向量同步时间',
  updated_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  created_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_doc_chunk (document_id, chunk_index),
  KEY idx_kb_id (knowledge_base_id),
  KEY idx_chunk_id (chunk_id),
  KEY idx_vector_status (vector_status),
  CONSTRAINT fk_chunk_doc FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
  CONSTRAINT fk_chunk_kb FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_bases (id) ON DELETE CASCADE
) ENGINE = InnoDB COMMENT = '文档切片表';

-- ---------- 会话表 ----------
CREATE TABLE IF NOT EXISTS conversations (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id           BIGINT UNSIGNED NOT NULL COMMENT '所属用户',
  title             VARCHAR(200)    NOT NULL DEFAULT '新会话' COMMENT '会话标题',
  knowledge_base_id BIGINT UNSIGNED NULL COMMENT '会话绑定的知识库（可为空，表示全局问答）',
  created_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  updated_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_id (user_id),
  KEY idx_kb_id (knowledge_base_id),
  CONSTRAINT fk_conv_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_conv_kb FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_bases (id) ON DELETE SET NULL
) ENGINE = InnoDB COMMENT = '会话表';

-- ---------- 会话消息表 ----------
CREATE TABLE IF NOT EXISTS conversation_messages (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  conversation_id BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
  role            VARCHAR(20)     NOT NULL COMMENT '角色：user / assistant / system / tool',
  content         MEDIUMTEXT      NOT NULL COMMENT '消息内容',
  metadata        JSON            NULL COMMENT '附加信息（如引用来源、工具调用结果）',
  created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_conversation_id (conversation_id),
  CONSTRAINT fk_msg_conv FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE CASCADE
) ENGINE = InnoDB COMMENT = '会话消息表';

-- ---------- AI 调用日志表 ----------
CREATE TABLE IF NOT EXISTS ai_call_logs (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id           BIGINT UNSIGNED NULL COMMENT '调用用户（可为空）',
  conversation_id   BIGINT UNSIGNED NULL COMMENT '所属会话（可为空）',
  request_type      VARCHAR(50)     NOT NULL DEFAULT 'CHAT' COMMENT '请求类型：CHAT / RAG_CHAT',
  tool_count        INT             NULL COMMENT 'Tool 调用次数（TOOL_CHAT 场景）',
  agent_steps       INT             NULL COMMENT 'Agent 执行步数（AGENT 场景）',
  workflow_intent   VARCHAR(20)     NULL COMMENT 'Workflow 意图：RAG / TOOL / CHAT',
  model             VARCHAR(100)    NULL COMMENT '使用的模型',
  prompt_tokens     INT             NULL COMMENT '输入 Token 数（API 未返回则为 NULL）',
  completion_tokens INT             NULL COMMENT '输出 Token 数（API 未返回则为 NULL）',
  total_tokens      INT             NULL COMMENT '总 Token 数（API 未返回则为 NULL）',
  latency_ms        BIGINT          NULL COMMENT '响应耗时（毫秒）',
  success           TINYINT(1)      NOT NULL DEFAULT 1 COMMENT '是否成功',
  error_code        VARCHAR(20)     NULL COMMENT '错误码（如 42901）',
  error_message     VARCHAR(1000)   NULL COMMENT '失败原因',
  created_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_user_id (user_id),
  KEY idx_created_at (created_at),
  KEY idx_request_type (request_type),
  CONSTRAINT fk_log_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
  CONSTRAINT fk_log_conv FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE SET NULL
) ENGINE = InnoDB COMMENT = 'AI 调用日志表';
