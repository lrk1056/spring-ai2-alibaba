# spring-ai-alibaba-example-agent（课程23~31）

Spring AI Alibaba Agent 框架示例合集，
注释与日志均为中文，并对接现有前端工程 `spring-ai2-alibaba-frontend` 的 `/class23` ~ `/class31` 页面。

## 模块与端口

| 模块 | 端口 | 承载课程 / 示例 |
| --- | --- | --- |
| `spring-ai-alibaba-example-agent-core` | 8106 | 课程23 ReactAgent（`/react`）、课程24 RAG Agent（`/rag`）、课程25 SQL Agent（`/sql`）、课程26 Skills Agent（`/skills`） |
| `spring-ai-alibaba-example-agent-graph` | 8107 | 课程27 StateGraph 可视化与 Studio 集成（`/graph`，Studio 调试台 `/chatui`） |
| `spring-ai-alibaba-example-agent-auditor` | 8108 | 课程28 LLM Auditor（`/auditor`） |
| `spring-ai-alibaba-example-agent-flight` | 8109 | 课程29 航班预订客服（`/flight`） |
| `spring-ai-alibaba-example-agent-a2a-server` | 8110 | 课程30 A2A 服务端（SaaAgent，服务端页签） |
| `spring-ai-alibaba-example-agent-a2a-client` | 8111 | 课程30 A2A 客户端（远程调用 SaaAgent，客户端页签） |
| `spring-ai-alibaba-example-agent-voice` | 8112 | 课程31 语音助手（框架事件流：`/voice/framework`、`/ws/voice/framework`；DashScope SDK：`/voice/sdk`、`/ws/voice/sdk`） |

## 运行

```bash
# 编译全部新模块
mvn -DskipTests -pl spring-ai-alibaba-example-agent -am compile

# 运行某个模块（示例）
mvn -pl spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-core spring-boot:run
```

- 所有模块共用环境变量 `AI_DASHSCOPE_API_KEY`（聊天默认 `qwen-plus`，向量 `text-embedding-v3`）。
- 课程27 引入了 `spring-ai-alibaba-studio`，启动后可访问 `http://localhost:8107/chatui` 使用 Studio 调试台；导出 Mermaid / PlantUML 流程图不需要 API Key，运行图或 Agent 需要 `AI_DASHSCOPE_API_KEY`。
- 课程28 可选 `TAVILY_API_KEY`，缺失时 `web_search` 工具自动降级并提示「未联网核验」。
- 课程31 语音助手使用 `fun-asr-realtime` 识别、`qwen-audio-3.1-tts-flash`（框架版）/ `cosyvoice-v3-flash`（SDK 版）合成，需 `AI_DASHSCOPE_API_KEY`。
- A2A 示例默认关闭 Nacos，使用静态 AgentCard 直连（先启动 8110，再启动 8111）；如需 Nacos 可修改 `application.yaml`。
- 课程26 的技能目录为模块根目录 `skills/`，可用 `SKILL_PROJECT_DIR` 覆盖。
- 每个模块根目录都有 `*-api.http` 可直接在 IDEA 中调试接口。
- 学习笔记见仓库 `doc/课程23-*.md` ~ `doc/课程31-*.md`。
