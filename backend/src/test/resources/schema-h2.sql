CREATE TABLE IF NOT EXISTS users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  username      VARCHAR(50)  NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  nickname      VARCHAR(50),
  email         VARCHAR(100),
  role          VARCHAR(20)  NOT NULL DEFAULT 'USER',
  status        TINYINT      NOT NULL DEFAULT 1,
  created_at    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
  updated_at    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS knowledge_bases (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(100) NOT NULL,
  description VARCHAR(500),
  owner_id    BIGINT NOT NULL,
  status      TINYINT NOT NULL DEFAULT 1,
  created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS documents (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  knowledge_base_id BIGINT NOT NULL,
  owner_id         BIGINT NOT NULL,
  original_name    VARCHAR(255) NOT NULL,
  stored_name      VARCHAR(255),
  file_path        VARCHAR(500),
  file_type        VARCHAR(20),
  file_size        BIGINT,
  status           VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  chunk_count      INT NOT NULL DEFAULT 0,
  error_message    VARCHAR(1000),
  created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS document_chunks (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  chunk_id          VARCHAR(64) NOT NULL,
  document_id       BIGINT NOT NULL,
  knowledge_base_id BIGINT NOT NULL,
  content           CLOB NOT NULL,
  chunk_index       INT NOT NULL,
  page_number       INT,
  vector_status     VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  vector_error      VARCHAR(1000),
  vector_updated_at TIMESTAMP,
  created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS conversations (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id           BIGINT NOT NULL,
  title             VARCHAR(200) NOT NULL DEFAULT '新会话',
  knowledge_base_id BIGINT,
  created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS conversation_messages (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  conversation_id BIGINT NOT NULL,
  role            VARCHAR(20) NOT NULL,
  content         CLOB NOT NULL,
  metadata        CLOB,
  created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_call_logs (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id           BIGINT,
  conversation_id   BIGINT,
  request_type      VARCHAR(50) NOT NULL DEFAULT 'CHAT',
  tool_count        INT,
  agent_steps       INT,
  workflow_intent   VARCHAR(20),
  model             VARCHAR(100),
  prompt_tokens     INT,
  completion_tokens INT,
  total_tokens      INT,
  latency_ms        BIGINT,
  success           TINYINT NOT NULL DEFAULT 1,
  error_code        VARCHAR(20),
  error_message     VARCHAR(1000),
  created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
