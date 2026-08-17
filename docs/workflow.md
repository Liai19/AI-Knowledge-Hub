# Workflow 与意图分类

## 概念区分（面试重点）

| 组件 | 职责 |
|---|---|
| Workflow | 路由：这个问题走哪条业务路径 |
| Agent | 动态决策：路径内部要不要调工具、调哪个、何时停止 |
| Tool | 实际执行：检索 / 文档信息 / 统计 |
| RAG | 知识检索：Embedding + Qdrant + Context |
| LLM | 推理与生成：分类、工具选择、最终回答 |

## Workflow 流程

```text
用户问题
  ↓ IntentClassifier（DeepSeek 输出严格 JSON {"intent":"RAG|TOOL|CHAT","confidence":x}）
  ↓ 格式异常 / 非法意图 → 安全回退 RAG
  ├── RAG  → RagService（检索 + 引用）
  ├── TOOL → AgentService（AgentLoop + Tool）
  └── CHAT → LlmService（直接对话，不调工具）
```

## 为什么要区分

把“路由决策”与“执行决策”分离，让每层职责单一：
Workflow 快而稳（一次分类调用），Agent 灵活（多轮工具决策），
避免把分类、规划、工具执行全部塞进一个超大类。
