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
