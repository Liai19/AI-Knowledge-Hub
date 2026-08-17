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
