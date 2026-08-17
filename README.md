# AI Knowledge Hub

企业级智能知识库与 Agent 问答系统（校招项目）。

## 当前进度：Phase 0 —— 项目初始化

已完成：

- Git 仓库初始化
- Spring Boot 3.5 + Java 21 后端骨架（健康检查 `/api/health`、统一响应、统一异常处理）
- Vue 3 + Vite 前端骨架（Element Plus、Vue Router、Pinia、Axios）
- `docker-compose.yml`（MySQL 8.4 / Redis 7 / Qdrant）
- `sql/schema.sql`（7 张核心业务表：用户、知识库、文档、切片、会话、消息、AI 调用日志）
- 环境变量模板 `.env.example`（AI / 数据库 / Redis / JWT 全部通过环境变量注入，杜绝硬编码密钥）

## 当前进度：Phase 1 —— 用户系统

- 注册 / 登录 / 登出 / 当前用户接口（JWT + BCrypt）
- Spring Security 无状态鉴权，未登录访问受保护接口返回 401
- 前端登录页、注册页、路由守卫、Token 持久化（localStorage）

## 当前进度：Phase 2 —— 知识库与文档管理

- 知识库 CRUD（创建 / 查询 / 编辑 / 删除），资源归属校验（用户只能操作自己的知识库）
- 文档上传（PDF / TXT / Markdown），文件类型、MIME、大小、%PDF 文件头校验
- 文档处理：解析 → 清洗 → Chunk 切分 → 存储 MySQL
- PDF 使用 Apache PDFBox 解析，逐页提取文本并保留页码
- Chunk 切分支持 `chunkSize` / `chunkOverlap` 配置，按句子边界切分
- 前端知识库页面、文档页面、Chunk 查看抽屉、Dashboard 真实数据统计

### 文档处理流程

```text
Upload（上传 + 校验）
   ↓
Parse（按类型选择 Parser：PDF / TXT / Markdown）
   ↓
Clean（文本规范化清洗，保留标题结构）
   ↓
Chunk（句子边界切分，chunkSize / chunkOverlap 可配置）
   ↓
Store（写入 document_chunks，更新 chunk_count）
   ↓
READY / FAILED（失败记录 error_message）
```

当前阶段 Chunk 文本先存入 MySQL 的 `document_chunks` 表，并预留 `chunk_id`
（UUID）字段；下一阶段（Phase 3）将对每个 Chunk 生成 Embedding，
以 `chunk_id` 作为 Qdrant 向量点 ID 写入向量数据库，再基于 Qdrant 做相似度检索。
MySQL 负责业务数据与 Chunk 原文，Qdrant 负责向量，二者职责分离。

## 当前进度：Phase 3 —— Embedding + Qdrant 向量检索

- OpenAI-compatible Embedding 接入（`EMBEDDING_BASE_URL` / `EMBEDDING_API_KEY` /
  `EMBEDDING_MODEL` / `EMBEDDING_DIMENSION`，可复用 LLM 的 Base URL / Key）
- `document_chunks` 增加 `vector_status`（PENDING / INDEXING / INDEXED / FAILED）、
  `vector_error`、`vector_updated_at`，MySQL 不保存向量数组
- Qdrant Collection `fitai_knowledge_chunks`（Cosine 距离），首次使用自动创建，
  已存在时校验维度与距离算法，不匹配则明确报错，绝不静默重建
- 向量化：`POST /api/documents/{id}/index`（跳过已 INDEXED）、
  `POST /api/documents/{id}/reindex`（删除旧 Points 后重建）
- 删除文档时同步删除 Qdrant Points（失败则事务回滚并报错，避免孤儿向量）
- 相似度检索：`POST /api/search`（Query Embedding → Qdrant 过滤搜索 → 阈值过滤 → Top K）
- 前端：文档页「建立索引 / 重新索引」、向量检索测试页、Dashboard 索引统计

### 为什么使用向量数据库？

关键词/规则检索无法理解语义。用户问“公司的年假怎么计算？”，文档里写的是
“累计工作满三年不满十年的，每年年假十天”——二者没有共同关键词，但语义相近。
向量数据库把文本映射到高维向量，用向量相似度衡量语义距离，才能支撑真正的 RAG。

### 为什么选择 Qdrant？

- 开源、Rust 实现，性能高，Docker 一键启动，本地演示零成本
- REST + gRPC 双接口，REST 便于讲解与调试
- 原生支持 payload 过滤（按 knowledgeBaseId 过滤）、Cosine 距离、批量 upsert

### 为什么使用 Cosine Similarity？

OpenAI-compatible Embedding 模型的输出经过归一化，向量范数为 1，此时
余弦相似度与内积等价，且不受向量长度影响，语义比较稳定，是 Embedding 检索的事实标准。

### Chunk 如何进入向量数据库？

```text
READY Chunk
  ↓ 读取未 INDEXED 的 Chunk
  ↓ 按 batch-size（默认 20）批量调用 Embedding API
  ↓ 以 chunk_id 为 Point ID 构造 payload（documentId / knowledgeBaseId /
  ↓   chunkIndex / pageNumber / content / documentName / fileType）
  ↓ Qdrant upsert（同 ID 覆盖，不会产生重复 Point）
  ↓ vector_status = INDEXED
```

### Query 如何检索？

```text
用户问题 → 归属校验（403）→ Query Embedding → Qdrant search
  ↓ Qdrant filter: knowledgeBaseId = 当前知识库
  ↓ score >= scoreThreshold
  ↓ Top K（1-20）按 score 降序返回
```

### 如何保证知识库隔离？

两层：1) 后端先校验 `knowledge_bases.owner_id`，非本人直接 403，不进入 Qdrant；
2) Qdrant 搜索请求必须携带 `knowledgeBaseId` filter，服务端构造，不信任客户端参数，
即使 Qdrant 被直接调用也无法跨库检索。

### 如何处理重新索引？

`reindex` 先按 `documentId` 删除 Qdrant Points，再把 MySQL 中该文档全部
Chunk 重置为 PENDING 后重新 Embedding + upsert。普通 `index` 只处理未 INDEXED
的 Chunk（已 INDEXED 跳过，FAILED 自动重试）。因此“MySQL Chunk 与 Qdrant Point
一一对应”：Chunk 删除 → Point 删除；Chunk 重建 → Point upsert；
文档重新索引 → 旧 Point 删除后重写。

### 如何保证 MySQL 与 Qdrant 基本一致？

以 MySQL 的 `vector_status` 为唯一事实来源：只有标记 INDEXED 的 Chunk 才认为
已同步；删除文档时先删 Qdrant 再删 MySQL，任一步失败都会回滚并返回错误，
不会留下“孤儿向量”。

### 批量 Embedding 说明

采用 OpenAI-compatible `/embeddings` 批量接口：每批最多 `EMBEDDING_BATCH_SIZE`
（默认 20）条文本一次请求返回，避免逐条请求。测试环境通过 Mock Embedding
Provider（固定维度向量）验证流程；正式运行与手工验收必须调用真实 Embedding API。

## 当前进度：Phase 4 —— DeepSeek + RAG 智能问答

- DeepSeek（OpenAI-compatible `/chat/completions`）接入，`LLM_BASE_URL` / `LLM_API_KEY` /
  `LLM_MODEL` 环境变量配置
- 完整 RAG：Query Embedding → Qdrant 检索 → TopK Context → Prompt → DeepSeek → 答案 + 引用
- 统一 System Prompt（角色 + 只依据上下文回答 + 防幻觉 + 闲聊处理）
- 引用来源由后端根据 Qdrant 检索结果生成（不解析 LLM 输出，防伪）
- 会话管理：conversations / conversation_messages（含引用 metadata），owner 校验
- AI 调用日志：ai_call_logs（request_type、真实 usage、latency、错误码），独立事务保证失败日志落库
- 前端：Chat 页面（Markdown 渲染、引用可点击查看 Chunk）、管理员 AI 日志页、Dashboard AI 统计

### RAG Architecture

```text
用户问题
  ↓ 权限校验（403）
  ↓ Query Embedding（Qwen3-Embedding-0.6B / 1024 维）
  ↓ Qdrant 相似度检索（knowledgeBaseId filter）
  ↓ Score >= threshold 过滤 → Top K
  ↓ RagContextBuilder 构造上下文（maxContextChunks / maxContextChars）
  ↓ PromptService 组装：System + 最近 N 条历史 + Context + 当前问题
  ↓ DeepSeek /chat/completions
  ↓ 答案 + Citation（由后端基于检索结果生成）
  ↓ 保存 Conversation / Message / AiCallLog
```

### Prompt Design

System Prompt 固定角色为“企业知识库智能助手”，核心规则：
只能依据【知识库上下文】回答事实问题；禁止编造；上下文不足时明确回复
“根据当前知识库内容无法确定，请尝试换一种问法或补充相关文档。”；
问候/闲聊可正常回答。检索结果为空时后端直接返回该提示，不调用 LLM。

### Context Retrieval

只把 Top K（默认 5）检索结果放入 Prompt，格式为 `[序号] 文档 / 页码 / 内容`，
并受 `max-context-chunks` 与 `max-context-chars`（默认 12000）双重限制；
对话历史只取最近 `conversation-history-size`（默认 10）条，单条消息超长截断，
防止上下文无限膨胀。

### Citation Design

引用数组完全由后端根据 Qdrant 命中结果生成（documentId / documentName /
pageNumber / chunkId / chunkIndex / score），保存到 assistant 消息的 metadata 中；
不解析 LLM 文本里的页码，杜绝 LLM 编造引用。

### Conversation Management

`conversations`（user_id / title / knowledge_base_id）与
`conversation_messages`（conversation_id / role / content / metadata）。
`POST /api/chat` 未传 conversationId 时自动创建会话；所有会话接口做 owner 校验，
用户 A 无法访问用户 B 的会话。

### AI Logging

每次 Chat 写入 `ai_call_logs`：request_type（RAG_CHAT / CHAT）、model、真实
prompt/completion/total tokens（API 未返回则 NULL）、latency_ms、success、
error_code、error_message。失败日志通过独立事务保存，即使外层事务回滚也不会丢失。

## 当前进度：Phase 5 —— Function Calling + Tool Calling

- DeepSeek Function Calling：messages + tools → DeepSeek → tool_calls → 后端执行 →
  tool 结果回传 → 最终答案；支持一次返回多个 Tool Call，最多 3 轮避免无限循环
- 三个真实 Tool（均做参数校验与 owner 权限校验，权限在 Tool 内部再次确认）：
  - `search_knowledge_base`：真实 Embedding + Qdrant 向量检索，返回 Chunk / 文档 / 页码 / score
  - `get_document`：文档元数据 + 向量索引状态
  - `get_knowledge_base_stats`：文档数 / Chunk 数 / 索引状态统计
- Tool 架构：`ToolRegistry`（注册表）→ `ToolDefinition`（name / description / JSON Schema）→
  `ToolExecutor`；未知工具、非法参数、执行异常都转换为可控错误结果回传模型，不崩溃
- Tool 调用完全由模型决策，不做 `contains("多少")` 之类的关键词判断
- `POST /api/chat` 新增 `mode=tool`（智能工具），RAG / 普通对话保持不变
- 会话消息支持 `TOOL` 角色（metadata 保存 toolName / arguments / result，不含任何密钥）
- AI 日志新增 `TOOL_CHAT` 与 `tool_count`
- 前端 Chat 新增「智能工具」模式，AI 回复下方折叠展示「调用工具：🔧 工具名 + 参数」

## 本地启动

详见后续阶段的 `docs/deployment.md`，当前最小启动方式：

```bash
# 1. 启动基础依赖（需要 Docker）
docker compose up -d

# 2. 初始化数据库（docker compose 首次启动会自动执行 sql/schema.sql）

# 3. 启动后端
cd backend
mvn spring-boot:run

# 4. 启动前端
cd frontend
npm install
npm run dev
```

## 健康检查

```bash
curl http://localhost:8080/api/health
```

返回 `database` / `redis` / `vectorStore` / `ai` 各组件状态；AI 未配置时返回 `"ai": "NOT_CONFIGURED"`，不影响系统启动。

> 本机说明：如果 8080 端口已被其他项目占用，可用环境变量覆盖后端端口并同步前端代理目标：
>
> ```bash
> # 后端
> $env:SERVER_PORT = '8081'; mvn spring-boot:run
> # 前端
> $env:VITE_API_TARGET = 'http://localhost:8081'; npm run dev
> ```

## 当前进度：Phase 6 —— Agent + Workflow

- Workflow：用 DeepSeek 对问题做意图分类（RAG / TOOL / CHAT，输出严格 JSON，
  格式异常安全回退 RAG），负责“应该走哪条业务路径”
- Agent：在 TOOL 路径内部做动态决策循环（AgentLoop），负责“路径内部如何执行”
- Agent Loop：每轮调用 LLM（携带 tools）→ 执行全部 tool_calls 并回传结果 →
  观察后继续或给出最终答案；支持一次返回多个 Tool Call、多轮决策
- 防失控：最大 5 步、最大 10 次 Tool 调用、单任务 30 秒超时、相同 Tool+参数
  重复调用检测、Tool 失败最多重试 1 次
- Agent 复用现有能力：EmbeddingService / QdrantService / RagContextBuilder /
  PromptService / ToolRegistry，不重复实现 RAG
- `POST /api/chat` 新增 `mode=agent`（智能 Agent），RAG / TOOL / CHAT 模式保持兼容
- AI 日志：request_type=AGENT + workflow_intent（RAG/TOOL/CHAT）+ agent_steps + tool_count
- 前端 Chat 新增「智能 Agent」模式，折叠展示「Agent 执行过程」（Step、工具、参数、
  成功状态、结果摘要），不展示模型隐藏推理

### Agent Architecture

```text
AgentService（准备上下文 / 持久化 / 日志）
    ↓
AgentLoop（决策循环：LLM → 观察 → Tool → 观察 → … → 最终答案）
    ↓
LlmService（推理）      ToolRegistry（选择与分发）
                              ↓
                      ToolExecutor（search / get_document / stats）
```

`AgentContext` 保存 userId / conversationId / knowledgeBaseId / 原始问题 /
messages / toolResults / step；Tool 结果必须进入下一轮 LLM Context。

### Workflow Architecture

```text
用户问题 → IntentClassifier（DeepSeek 严格 JSON，异常回退 RAG）
    ↓
┌─────────┬──────────┬──────────┐
│ RAG     │ TOOL     │ CHAT     │
│ RagService │ AgentService │ LlmService │
└─────────┴──────────┴──────────┘
```

关键区分（面试重点）：

- Workflow = 路由：决定“这个问题走哪条业务路径”
- Agent = 动态决策：在路径内部判断“要不要调工具、调哪个、何时停止”
- Tool = 实际执行：检索 / 文档信息 / 统计
- RAG = 知识检索：Embedding + Qdrant + Context
- LLM = 推理与生成：分类、工具选择、最终回答

### Agent Loop

```text
while step < maxSteps:
    LLM(messages + tools)
    if 无 tool_calls → 最终答案，返回
    if tool_calls:
        执行全部 Tool（逐个校验权限与参数）
        保存 Tool Result，继续下一轮
    if 无法处理 → 受控错误
```

### Tool Selection

Tool 的选择完全由模型通过 Function Calling 决定，不做关键词判断；
模型被明确告知当前用户可用的知识库列表，且每个 Tool 执行时后端再次校验归属。

### Loop Protection

- 最大步数 5（`AGENT_MAX_STEPS`）
- 最大 Tool 调用 10（`AGENT_MAX_TOOL_CALLS`）
- 单任务最长 30 秒（`AGENT_TIMEOUT_SECONDS`），超时返回“任务执行时间过长…”
- 相同 Tool + 参数重复出现即终止（检测到重复的工具调用）
- Tool 失败告知模型，最多重试 1 次，不无限重试
