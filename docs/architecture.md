# 系统总体架构

AI Knowledge Hub 是一个企业级智能知识库与 Agent 问答系统，采用前后端分离 + 分层架构。

```text
┌──────────────────────────────────────────────────────────────┐
│ 前端 Vue 3 + Vite + Element Plus（Nginx 静态托管，/api 反向代理） │
└──────────────────────────┬───────────────────────────────────┘
                           │ REST / JSON / JWT Bearer
┌──────────────────────────▼───────────────────────────────────┐
│ Spring Boot 3.5（Java 21）                                     │
│  Controller 层：Auth / KnowledgeBase / Document / Search /    │
│                Conversation / Chat / Dashboard / Admin        │
│  Service 层：业务编排 + 资源归属校验                             │
│  安全层：Spring Security + JWT Filter + BCrypt                 │
└───────┬──────────────────────┬────────────────────┬──────────┘
        │                      │                    │
   MySQL（业务数据）       Redis（缓存）         AI Layer
        │                      │                    │
  users / knowledge_bases /   用户信息缓存          ┌────────────┐
  documents / document_chunks 会话消息缓存          │ Embedding  │
  conversations / messages /   (Cache Aside)       │ Qdrant     │
  ai_call_logs                                     │ DeepSeek   │
                                                  └────────────┘
```

## 分层职责

- **Controller**：只接收请求、参数校验、调用 Service、返回统一响应 `{code, message, data}`
- **Service**：业务编排、事务、归属校验（`SecurityUtils.requireCurrentUserId()`）
- **AI Layer**：`ai/embedding`、`ai/llm`、`ai/rag`、`ai/tool`、`ai/agent`、`ai/workflow`
- **数据层**：MyBatis Mapper（XML SQL 参数化）、MySQL、Redis、Qdrant

## 核心调用链

```text
用户 → Vue → /api/chat
     → ChatController
     → RagService / ToolChatService / WorkflowService(Agent)
     → EmbeddingService → QdrantService
     → PromptService → LlmService → DeepSeek
     → CitationBuilder（引用由后端基于检索结果生成）
     → Conversation / AiCallLog 落库
```

所有外部 AI 密钥通过环境变量注入，代码与仓库中不含任何真实密钥。
