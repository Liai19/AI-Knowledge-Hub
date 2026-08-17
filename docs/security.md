# 安全设计

## 认证与授权

- 密码：BCrypt（`BCryptPasswordEncoder`），数据库只存哈希
- JWT：HS256，Secret 来自环境变量 `JWT_SECRET`（未配置时生成随机密钥并告警）
- Spring Security：无状态会话，`JwtAuthenticationFilter` 解析 Bearer Token
- 未登录访问受保护接口 → 401（code 40101）；无权限 → 403
- 角色：USER / ADMIN，`/api/admin/**` 仅 ADMIN

## 资源归属校验

- 知识库 / 文档 / 会话 / Tool：统一通过 `SecurityUtils.requireCurrentUserId()`
  与 owner 比对，用户 A 无法访问/修改/删除用户 B 的资源
- Agent/Tool 参数来自模型，执行时再次校验归属，防止越权检索

## API Key 管理

- DeepSeek / Embedding / JWT Secret / 数据库密码全部环境变量化
- `.env` 被 .gitignore 忽略；代码、README、Dockerfile、compose 不含真实密钥
- 日志不打印 Key、JWT、密码

## 文件上传安全

- 扩展名白名单 + MIME 校验 + PDF `%PDF-` 文件头校验
- 文件名经 `Path.getFileName()` 清洗，拒绝路径穿越；磁盘文件名为 UUID
- 大小限制（`UPLOAD_MAX_SIZE_MB`，默认 20MB）；前端不接触绝对路径

## 数据隔离

- Qdrant 搜索 filter 由服务端构造 `knowledgeBaseId`，不信任客户端参数
- 引用来源只来自当前知识库检索结果

## 错误码约定

40001 参数校验 / 40002 登录失败 / 40003 文件为空 / 40004 类型不支持 /
40005 AI 未配置 / 40101 未登录 / 40301-40303 无权访问 / 40402-40403 不存在 /
40901 用户名重复 / 41301 文件过大 / 42201 文档解析失败 / 42901 限流 /
50002 维度不匹配 / 50201-50210 AI 服务异常 / 50211-50214 Agent 终止原因。
