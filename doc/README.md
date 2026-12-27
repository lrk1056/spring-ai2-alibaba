# Spring AI Alibaba 2.1 课程笔记索引

| 课程 | 工程模块 | 端口 | 文档 |
|---|---|---|---|
| 1 | spring-ai2-alibaba-example-chat | 8081 | 课程1-基础聊天与Advisor-学习笔记.md |
| 2 | spring-ai2-alibaba-example-prompt | 8082 | 课程2-提示词与模板-学习笔记.md |
| 3 | spring-ai2-alibaba-example-structured-output | 8083 | 课程3-结构化输出-学习笔记.md |
| 4 | spring-ai2-alibaba-example-session-memory | 8084 | 课程4-内存会话记忆-学习笔记.md |
| 5 | spring-ai2-alibaba-example-session-memory-redis | 8085 | 课程5-Redis会话记忆-学习笔记.md |
| 6 | spring-ai2-alibaba-example-session-memory-mysql | 8086 | 课程6-MySQL会话记忆-学习笔记.md |
| 7 | spring-ai2-alibaba-example-tools | 8087 | 课程7-工具调用-学习笔记.md |
| 8 工程2 | spring-ai2-alibaba-example-mcp-server | 8088 | 课程8工程2-MCPServer-学习笔记.md |
| 8 工程3 | spring-ai2-alibaba-example-mcp-client | 8089 | 课程8工程3-MCPClient与降级-学习笔记.md |
| 8 工程1 | spring-ai2-alibaba-example-mcp-invoke | 8090 | 课程8工程1-MCP调用-学习笔记.md |
| 9 | spring-ai2-alibaba-example-vector | 8091 | 课程9-向量与相似度-学习笔记.md |
| 10 | spring-ai2-alibaba-example-skill | 8092 | 课程10-Skill技能-学习笔记.md |
| 11 | spring-ai2-alibaba-example-milvus | 8093 | 课程11-Milvus向量库与RAG-学习笔记.md |
| 12 | spring-ai2-alibaba-example-decision | 8094 | 课程12-DecisionModel抉择模型-学习笔记.md |
| 13 | spring-ai2-alibaba-example-simple-rag | 8095 | 课程13-Redis-SimpleRAG-学习笔记.md |
| 14 | spring-ai2-alibaba-example-bailian-agent | 8096 | 课程14-百炼应用内容合规审核-学习笔记.md |
| 15 | spring-ai2-alibaba-example-multimodal | 8097 | 课程15-多模态示例-学习笔记.md |
| 16 | spring-ai2-alibaba-example-evaluation | 8098 | 课程16-质量评估-学习笔记.md |
| 17 | spring-ai2-alibaba-example-sanbox | 8099 | 课程17-沙箱工具-学习笔记.md |
| 18 | spring-ai2-alibaba-example-elasticsearch-rag | 8100 | 课程18-Elasticsearch混合检索RAG-学习笔记.md |
| 19 | spring-ai2-alibaba-example-sql | 8101 | 课程19-NL2SQL自然语言查询数据库-学习笔记.md |
| 20 | spring-ai2-alibaba-example-nl2sql | 8102 | 课程20-NL2SQL完整链路与Graph编排-学习笔记.md |
| 21 | spring-ai2-alibaba-example-observability | 8103 | 课程21-可观测性-学习笔记.md |
| 22 | spring-ai-alibaba-mcp-example-auth（client 8104 / server 8105） | 8104 / 8105 | 课程22-MCP鉴权双模式-学习笔记.md |
| 23 | spring-ai-alibaba-example-agent-core（/react） | 8106 | 课程23-ReactAgent工具与记忆-学习笔记.md |
| 24 | spring-ai-alibaba-example-agent-core（/rag） | 8106 | 课程24-RAG-Agent知识问答-学习笔记.md |
| 25 | spring-ai-alibaba-example-agent-core（/sql） | 8106 | 课程25-SQL-Agent自然语言查库-学习笔记.md |
| 26 | spring-ai-alibaba-example-agent-core（/skills） | 8106 | 课程26-Skills-Agent技能机制-学习笔记.md |
| 27 | spring-ai-alibaba-example-agent-graph | 8107 | 课程27-Graph可视化与Studio集成-学习笔记.md |
| 28 | spring-ai-alibaba-example-agent-auditor | 8108 | 课程28-LLM审校多Agent编排-学习笔记.md |
| 29 | spring-ai-alibaba-example-agent-flight | 8109 | 课程29-航班预订客服Agent-学习笔记.md |
| 30 | spring-ai-alibaba-example-agent-a2a-server（服务端 8110）/ a2a-client（客户端 8111） | 8110 / 8111 | 课程30-A2A服务端与客户端-学习笔记.md |
| 31 | spring-ai-alibaba-example-agent-voice（/voice/framework、/voice/sdk） | 8112 | 课程31-语音助手-学习笔记.md |

## 构建与运行

```bash
# 全量构建（仓库根目录）
mvn -DskipTests clean package

# 单模块运行
mvn -pl spring-ai2-alibaba-example-chat spring-boot:run
```

- 端口按课程编号递增分配，课程8三个工程共用 8088～8090。
- 课程10 的技能放在模块根目录 `skills/`（文件系统注册中心），启动时需在模块目录下执行，或用 `--skill.project-dir` 指定绝对路径。
- 课程11 依赖本地 Milvus（默认 `localhost:19530`），启动前先启动 Milvus standalone；集合、索引由 `initialize-schema: true` 自动创建。
- 课程12 需要 `AI_DASHSCOPE_API_KEY` 和 `AI_DASHSCOPE_DECISION_BASE_URL`（工作空间网关），调用百炼 `decision-model`。
- 课程13 需要 Redis Stack（含 RediSearch），默认 `localhost:6379`；启动后自动创建 `course13-simple-rag-index`。
- 课程14 需要 `AI_DASHSCOPE_API_KEY` 与已发布的百炼应用；应用 ID 默认配置在模块中，可用 `DASHSCOPE_AGENT_APP_ID` 覆盖。云端知识库还要求账号具备百炼文件与知识库权限。
- 课程15 需要 `AI_DASHSCOPE_API_KEY`；多模态 Bean 在启动期校验密钥，缺失时应用无法启动。图像生成为异步任务，首次调用约 10～30 秒。
- 课程16 需要 `AI_DASHSCOPE_API_KEY`（聊天 `qwen-plus`、向量 `text-embedding-v3`）；启动时自动向内置 SimpleVectorStore 写入语料，评估接口由 LLM 当裁判，单次调用较慢。
- 课程21 需要 `AI_DASHSCOPE_API_KEY`，并在本地启动 Zipkin（模块目录下 `docker compose up -d`，默认 `localhost:9411`）；前端页面 `/class21`。
- 课程22 需要先启动 `spring-ai-alibaba-mcp-example-auth-server`（8105），再启动 `spring-ai-alibaba-mcp-example-auth-client`（8104），聊天需要 `AI_DASHSCOPE_API_KEY`；前端页面 `/class22`。
- 课程23~31 位于聚合目录 `spring-ai-alibaba-example-agent`：10 个示例合并为 7 个可启动模块（core 8106 承载 React/RAG/SQL/Skills；graph 8107 承载 StateGraph 可视化与 Studio 集成；auditor 8108；flight 8109；a2a-server 8110；a2a-client 8111；voice 8112 承载框架版与 SDK 版语音）。聊天类示例需要 `AI_DASHSCOPE_API_KEY`；课程27 的 Mermaid / PlantUML 图导出不依赖 API Key，Studio 调试台地址为 `http://localhost:8107/chatui`；课程28 可选 `TAVILY_API_KEY`（缺失时降级为不联网核验）；课程30 包含 A2A 服务端与客户端（前端 `/class30` 用 tab 切换），联调顺序为先启动 8110 再启动 8111（已关闭 Nacos，用静态 AgentCard 直连）；课程31 语音助手（框架事件流版 / DashScope SDK 版，模型 `qwen-audio-3.1-tts-flash`、`cosyvoice-v3-flash`、`fun-asr-realtime`）需要 `AI_DASHSCOPE_API_KEY`；前端页面 `/class23` ~ `/class31`（`/class32`、`/class33` 已合并到 `/class31`）。
- 课程17 需要 `AI_DASHSCOPE_API_KEY` 且本机 Docker 已启动；沙箱工具首次调用会拉取镜像，耗时较长。
- 课程18 需要本地 Elasticsearch（默认 `localhost:9200`）与 `AI_DASHSCOPE_API_KEY`；索引与向量字段由 `initialize-schema: true` 自动创建，首次启动自动写入 6 篇课程语料；前端页面 `/class18`。
- MCP 联调顺序：mcp-server（8088）→ mcp-invoke（8090）/ mcp-client（8089）。
- 前端工程 `spring-ai2-alibaba-frontend` 使用 npm/Vite，不参与 Maven 构建。
