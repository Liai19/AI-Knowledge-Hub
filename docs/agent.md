# Agent 与 Tool Calling

## Tool 架构

```text
ToolRegistry（注册表）
  ↓ 按 name 分发
ToolExecutor（接口：definition() / execute(args, userId)）
  ├── search_knowledge_base：真实 Embedding + Qdrant 检索
  ├── get_document：文档元数据 + 向量索引状态
  └── get_knowledge_base_stats：文档/Chunk/索引统计
```

每个 Tool 定义包含 name / description（说明何时使用）/ JSON Schema parameters；
参数来自模型，执行前必须校验类型、必填、范围，并再次做 owner 校验。

## Agent Loop

```text
AgentService（准备上下文 / 持久化 / AGENT 日志）
  ↓
AgentLoop（决策循环）
  while step < maxSteps:
      LLM(messages + tools)
      if 无 tool_calls → 最终答案
      if tool_calls → 逐个执行 → Tool Result 回传 → 下一轮
```

`AgentContext` 保存 userId / conversationId / knowledgeBaseId / 原始问题 /
messages / steps / citations / step 计数。

## 防失控

- `max-steps=5`（AGENT_MAX_STEPS）
- `max-tool-calls=10`（AGENT_MAX_TOOL_CALLS）
- `timeout-seconds=30`（AGENT_TIMEOUT_SECONDS）
- 相同 Tool + 参数重复调用检测（连续重复即终止）
- Tool 失败最多重试 1 次，之后把错误告知模型由其决策

## 多步示例

“这个知识库有多少份文档？其中 demo.pdf 有多少 Chunk？”：
Step1 调 `get_knowledge_base_stats` + `search_knowledge_base`；
Step2 调 `get_document`；Step3 汇总答案。是否继续调用由模型自主决定。
