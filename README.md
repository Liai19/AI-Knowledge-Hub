# AI Knowledge Hub

企业级智能知识库与 Agent 问答系统：RAG 检索增强生成 + Function Calling +
可控 Agent Loop + Workflow 意图路由，前后端分离、Docker 一键部署的完整 AI 应用工程。

## Demo

- 前端：`http://localhost:5173`（本地开发）或 `http://localhost:8082`（Docker）
- 后端健康检查：`http://localhost:8081/api/health`
- Swagger UI：`http://localhost:8081/swagger-ui.html`（Docker 后端同端口）

演示账号：在页面注册即可（示例文档已含《员工手册》《产品技术文档》《项目开发规范》）。

## Features

- 用户认证：注册 / 登录 / JWT / BCrypt / 角色（USER/ADMIN）
- 知识库：CRUD + owner 归属校验
- 文档：PDF / TXT / Markdown 上传、解析、Chunk 切分、状态流转
- RAG：真实 Embedding（Qwen3-Embedding-0.6B）+ Qdrant 向量检索 + 引用来源
- AI 对话：知识库问答 / 普通对话 / 智能工具 / 智能 Agent 四种模式
- Function Calling：`search_knowledge_base` / `get_document` / `get_knowledge_base_stats`
- Agent：可控决策循环（限步 / 限次 / 超时 / 重复检测）
- Workflow：DeepSeek 意图分类路由（RAG / TOOL / CHAT，异常回退）
- 会话管理 + AI 调用日志 + Dashboard 真实统计
- Redis 缓存（Cache Aside + 降级）、Docker 全栈部署、Swagger 文档

## Architecture

```text
Vue 3（Nginx）
  ↓ /api
Spring Boot（Controller → Service）
  ├── Spring Security / JWT
  ├── MySQL（业务数据）
  ├── Redis（缓存）
  └── AI Layer
        ├── Embedding（SiliconFlow / Qwen3）
        ├── Qdrant（向量检索）
        ├── DeepSeek（LLM）
        ├── RAG / Tool / Agent / Workflow
```

详细架构见 [docs/architecture.md](docs/architecture.md)。

## Tech Stack

- 后端：Java 21、Spring Boot 3.5、Spring Security、MyBatis、MySQL 8、Redis、
  Spring AI 风格自研 AI 层、Apache PDFBox、jjwt、springdoc-openapi
- 前端：Vue 3、Vite、Element Plus、Vue Router、Pinia、Axios、ECharts、marked
- AI：Qwen3-Embedding-0.6B（1024 维）、DeepSeek（OpenAI-compatible）、Qdrant
- 部署：Docker / Docker Compose（MySQL、Redis、Qdrant、Backend、Frontend）

## Core AI Capabilities

1. **RAG**：文档 → Chunk → Embedding → Qdrant → Query Embedding → TopK Context →
   DeepSeek → 答案 + Citation（引用由后端基于检索结果生成，防伪造）
2. **Function Calling**：模型自主决定调用工具；工具内部再次做权限校验
3. **Agent**：AgentLoop 多轮决策，Tool 结果回传，直到最终答案
4. **Workflow**：意图分类路由 RAG / TOOL / CHAT，异常安全回退

见 [docs/rag.md](docs/rag.md)、[docs/agent.md](docs/agent.md)、[docs/workflow.md](docs/workflow.md)。

## Screenshots

![Dashboard](docs/screenshots/1-dashboard.png)
![RAG Chat](docs/screenshots/5-chat-rag.png)
![Agent](docs/screenshots/7-agent.png)
![Swagger](docs/screenshots/8-swagger.png)

完整截图见 `docs/screenshots/`（Dashboard / 知识库 / 文档 / 向量检索 / Chat-RAG /
工具调用 / Agent / Swagger / Docker 部署 / AI 日志）。

## Quick Start

前置：Java 21、Maven、Node 20+、Docker（可选）。

```bash
cp .env.example .env          # 填写 LLM_API_KEY / EMBEDDING_API_KEY / JWT_SECRET

# 方式一：Docker 全栈
docker compose up -d --build
# 前端 http://localhost:8082，后端 http://localhost:8081

# 方式二：本地开发
docker compose up -d mysql redis qdrant   # 基础依赖
cd backend  && mvn spring-boot:run        # http://localhost:8080（本机冲突可 SERVER_PORT=8081）
cd frontend && npm install && npm run dev # http://localhost:5173
```

## Docker

```bash
docker compose up -d --build
docker compose ps            # mysql/redis/qdrant/backend/frontend 全部 healthy
```

镜像多阶段构建：后端 Maven→JRE，前端 Node→Nginx；容器间通过服务名通信；
密钥全部由 `.env` 注入（`docker-compose.yml` 无任何硬编码密钥）。
详见 [docs/deployment.md](docs/deployment.md)。

## API Docs

- 本地：`http://localhost:8080/swagger-ui.html`（或 8081）
- Docker：`http://localhost:8081/swagger-ui.html`
- JSON：`/v3/api-docs`
- 使用：点击右上角 Authorize，输入 `Bearer <登录返回的 token>`，即可调试受保护接口

接口清单见 [docs/api.md](docs/api.md)。

## Environment Variables

复制 `.env.example` 为 `.env` 并填写（`.env` 已被 Git 忽略）：

| 变量 | 说明 |
|---|---|
| `LLM_BASE_URL` / `LLM_API_KEY` / `LLM_MODEL` | DeepSeek 等 OpenAI-compatible LLM |
| `EMBEDDING_BASE_URL` / `EMBEDDING_API_KEY` / `EMBEDDING_MODEL` / `EMBEDDING_DIMENSION` | Embedding（硅基流动等） |
| `JWT_SECRET` | JWT 签名密钥 |
| `DB_*` / `REDIS_*` / `QDRANT_URL` | 基础依赖连接 |
| `RAG_*` / `AGENT_*` / `UPLOAD_*` | RAG / Agent / 上传参数 |

未配置 AI 时系统可正常启动，AI 功能提示“未配置 AI 服务”。

## Project Structure

```text
backend/src/main/java/com/fitai/
├── controller/     # Auth / KnowledgeBase / Document / Search / Conversation / Chat / Dashboard / Admin
├── service/        # 业务编排（含 DocumentIndex / Dashboard / FileStorage / AiLog）
├── mapper/         # MyBatis Mapper + resources/mapper/*.xml
├── entity/ dto/ vo/
├── security/       # JWT、Spring Security、SecurityUtils
├── ai/
│   ├── embedding/  # EmbeddingService
│   ├── llm/        # LlmService（OpenAI-compatible）
│   ├── rag/        # RagService / RagContextBuilder / CitationBuilder
│   ├── tool/       # ToolRegistry / ToolExecutor / 三个 Tool
│   ├── agent/      # AgentService / AgentLoop / AgentContext
│   └── workflow/   # WorkflowService / IntentClassifier
├── cache/          # CacheService（Redis Cache Aside）
├── config/         # 属性配置 + OpenAPI + RestClient + CORS
└── exception/      # 统一异常处理

frontend/src/
├── api/ stores/ router/ layout/
└── views/          # login / register / dashboard / knowledge / documents / search / chat / admin

docker/             # backend.Dockerfile / frontend.Dockerfile / nginx.conf
docs/               # architecture / database / api / rag / agent / workflow / redis / deployment / security
sql/schema.sql      # 完整 DDL
```

## Testing

```bash
cd backend && mvn clean test     # 103 个测试（认证/权限/文档/RAG/向量/工具/Agent/Workflow/缓存/OpenAPI）
cd frontend && npm run build
```

## Security

JWT + BCrypt、资源归属校验（知识库/文档/会话/Tool）、API Key 环境变量化、
文件上传白名单与路径穿越防护、Qdrant 知识库隔离、日志脱敏。
详见 [docs/security.md](docs/security.md)。

## Known Limitations

- 没有消息队列：文档处理为同步流程，未异步化
- 没有 SSE Streaming：聊天为完整响应返回
- 不是高并发系统：未做专门压力测试，无连接池调优承诺
- Agent 依赖外部 LLM（DeepSeek），质量和成本受模型影响
- 没有 Kubernetes / CI-CD / 多租户 / 微服务
- Embedding / DeepSeek API 需要外部配置（`.env`）
- 单 Agent、单知识库维度隔离；未实现 MCP / Multi-Agent / Web Search

## Future Improvements

- SSE 流式输出与前端打字机效果
- 文档处理异步化（MQ）与断点续传
- 自动更新会话标题、管理员图表（ECharts 已引入）
- CI/CD（GitHub Actions）与 Kubernetes 部署清单
- 多租户与细粒度权限（部门/角色）
