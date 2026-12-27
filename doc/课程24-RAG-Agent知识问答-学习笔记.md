# 课程24 · RAG Agent 知识问答（Agentic RAG）— 学习笔记

## 目标
把「知识检索」做成工具交给 Agent，由模型自主决定是否检索、检索几次，而不是每次请求都强制拼接上下文。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-core`（端口 8106）
- 配置：`com.lrk.agent.core.rag.RagAgentConfig`
- 检索工具：`rag.KnowledgeRetrievalTool`（`retrieve_knowledge`，内部用 `SimpleVectorStore.similaritySearch`）
- 知识文档：`src/main/resources/knowledge/*.md`（启动时按空行切片写入向量库）
- 接口：`rag.RagController` → `POST /rag/chat`

## 核心要点
1. `SimpleVectorStore.builder(embeddingModel).build()` 创建内存向量库，Embedding 模型由 DashScope starter 自动装配（`text-embedding-v3`）。
2. 文档切片附带 `source` 元数据（文件名），检索结果拼成文本返回给模型，回答末尾要求列出参考文件名。
3. 系统提示明确：涉及框架概念/用法/配置时先调用 `retrieve_knowledge`；资料不足时直接说明未覆盖，避免编造。

## 接口示例
```json
POST /rag/chat
{ "message": "ReactAgent 怎么注册工具？", "threadId": "rag-demo-1" }
```

## 前端
页面 `/class24`（`RagAgentView.vue`），代理 `/api/class24` → 8106。

## 降级与配置
- 启动时若未配置 `AI_DASHSCOPE_API_KEY`，向量化失败会打印告警并跳过写入，不影响应用启动；检索工具会返回明确提示。
