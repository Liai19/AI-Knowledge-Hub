# API 文档

完整交互式文档：Swagger UI（`/swagger-ui.html`，需登录后 Authorize 填 `Bearer <token>`）。
本文档列出主要 REST API。统一响应：`{"code":0,"message":"success","data":...}`；
`code` 为 0 表示成功，错误码含义见 docs/security.md。

## 认证 `/api/auth`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/auth/register | 注册，返回 token + user |
| POST | /api/auth/login | 登录，返回 token + user |
| GET | /api/auth/me | 当前用户（JWT） |
| POST | /api/auth/logout | 登出（JWT） |

## 知识库 `/api/knowledge-bases`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/knowledge-bases | 创建 |
| GET | /api/knowledge-bases | 我的列表（含 docCount） |
| GET | /api/knowledge-bases/{id} | 详情 |
| PUT | /api/knowledge-bases/{id} | 更新 |
| DELETE | /api/knowledge-bases/{id} | 删除（级联） |

## 文档 `/api`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/knowledge-bases/{kbId}/documents | 上传（multipart，PDF/TXT/MD） |
| GET | /api/knowledge-bases/{kbId}/documents | 文档列表 |
| GET | /api/documents/{id} | 详情 |
| DELETE | /api/documents/{id} | 删除（同步删向量） |
| GET | /api/documents/{id}/chunks | Chunk 列表 |
| POST | /api/documents/{id}/index | 建立向量索引 |
| POST | /api/documents/{id}/reindex | 重新索引 |

## 检索 / 会话 / 对话 / 统计

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/search | 向量相似度检索 |
| POST | /api/conversations | 创建会话 |
| GET | /api/conversations | 会话列表 |
| GET | /api/conversations/{id} | 会话详情 |
| DELETE | /api/conversations/{id} | 删除会话 |
| GET | /api/conversations/{id}/messages | 会话消息 |
| POST | /api/chat | AI 对话（mode=rag/plain/tool/agent） |
| GET | /api/dashboard/stats | Dashboard 统计 |
| GET | /api/dashboard/ai-stats | AI 调用统计 |
| GET | /api/admin/ai-logs | 管理员 AI 日志（ADMIN） |
| GET | /api/health | 健康检查（免认证） |

## Chat 请求示例

```json
{
  "conversationId": 1,
  "knowledgeBaseId": 1,
  "message": "公司的年假怎么计算？",
  "mode": "rag"
}
```

`mode`：`rag` 知识库问答 / `plain` 普通对话 / `tool` 智能工具 / `agent` 智能 Agent。
