# 部署说明

## 本地启动

前置：Java 21、Maven 3.9+、Node 20+、MySQL 8、Redis 7、Qdrant（或 Docker）。

```bash
# 1. 基础依赖（Docker）
docker compose up -d mysql redis qdrant

# 2. 数据库初始化（compose 首次启动自动执行 sql/schema.sql；
#    本机 MySQL 则手动执行：mysql -uroot -p < sql/schema.sql）

# 3. 后端（配置见 .env，复制 .env.example 为 .env）
cd backend && mvn spring-boot:run

# 4. 前端
cd frontend && npm install && npm run dev   # http://localhost:5173
```

> 本机 8080 若被占用：后端 `SERVER_PORT=8081`，前端 `VITE_API_TARGET=http://localhost:8081 npm run dev`。

## Docker 全栈

```bash
docker compose up -d --build
```

服务：MySQL（宿主 3307）、Redis（6379）、Qdrant（6333/6334）、
Backend（宿主 8081）、Frontend（宿主 8082）。
前端页面：http://localhost:8082；后端健康检查：http://localhost:8081/api/health。

## 环境变量（见 .env.example）

| 变量 | 说明 |
|---|---|
| DB_HOST / DB_PORT / DB_NAME / DB_USERNAME / DB_PASSWORD | MySQL |
| REDIS_HOST / REDIS_PORT / REDIS_PASSWORD | Redis |
| QDRANT_URL / QDRANT_COLLECTION | Qdrant |
| LLM_BASE_URL / LLM_API_KEY / LLM_MODEL | DeepSeek（OpenAI-compatible） |
| EMBEDDING_BASE_URL / EMBEDDING_API_KEY / EMBEDDING_MODEL / EMBEDDING_DIMENSION | Embedding（SiliconFlow 等） |
| JWT_SECRET | JWT 签名密钥（≥32 字节建议） |
| RAG_* / AGENT_* / UPLOAD_* | RAG/Agent/上传参数 |

所有密钥只存在于 `.env`（已 gitignore），容器通过 environment 注入。

## 健康检查

`GET /api/health` 返回 database / redis / vectorStore / qdrant / embedding / ai 状态；
AI 未配置返回 `NOT_CONFIGURED`，不影响启动。
