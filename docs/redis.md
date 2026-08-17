# Redis 缓存策略

采用 **Cache Aside**：先查 Redis，miss 再查 MySQL 并回写；更新/删除时失效缓存。
Redis 不可用时自动降级回数据库，只记录 warning，不影响业务。

## 场景一：用户信息缓存

- Key：`user:profile:{userId}`
- TTL：30 分钟（`USER_PROFILE_CACHE_TTL`）
- 读取：`GET /api/auth/me` → Redis → miss → MySQL → SET
- 失效：登出时 DELETE；用户资料变更场景可调用 `CacheService.evictUserProfile`

## 场景二：会话最近消息缓存

- Key：`conversation:messages:{conversationId}`
- TTL：10 分钟（`CONVERSATION_MESSAGES_CACHE_TTL`）
- 读取：`GET /api/conversations/{id}/messages`（owner 校验在后端完成，Redis 不作为权限依据）
- 失效：新消息写入（USER/ASSISTANT/TOOL）与删除会话时 DELETE

## 设计原则

- 只缓存读多写少、一致性要求不高的数据
- 权限判断永远走数据库与 SecurityContext，缓存只存数据
- 所有 Redis 操作 try-catch 包裹：不可用时回退 MySQL 并记录 warning
