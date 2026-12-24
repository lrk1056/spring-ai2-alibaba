# Spring AI Alibaba 学习演示前端

一个统一的 Vue 3 + TypeScript + Vite 前端，用于演示 `spring-ai2-alibaba-example-*` 系列后端课程工程的接口。每个课程对应一个页面，预置了与后端一致的请求参数，支持同步/流式对话、结果渲染与操作按钮。

## 环境要求

- Node.js 18+（推荐 20+）
- 后端各课程工程按需启动（JDK 21 + Spring Boot 4.2.0）

## 安装与使用

```bash
cd spring-ai2-alibaba-frontend
npm install
npm run dev       # 开发模式，默认 http://localhost:5173
npm run build     # 类型检查 + 生产构建
npm run preview   # 预览构建产物
```

运行前先在后端各工程设置环境变量 `AI_DASHSCOPE_API_KEY`，再用各自的 `./mvnw spring-boot:run` 启动。

## 环境变量

接口基址集中在 `.env.development`，全部使用同源相对路径，由 `vite.config.ts` 的 `server.proxy` 转发到对应后端端口，因此开发环境不产生跨域：

| 变量 | 后端工程 | 端口 | 开发环境取值 |
|---|---|---|---|
| `VITE_API_CHAT` | spring-ai2-alibaba-example-chat | 8081 | `/api/class1` |
| `VITE_API_PROMPT` | spring-ai2-alibaba-example-prompt | 8082 | `/api/class2` |
| `VITE_API_STRUCTURED` | spring-ai2-alibaba-example-structured-output | 8083 | `/api/class3` |
| `VITE_API_SESSION` | spring-ai2-alibaba-example-session-memory | 8084 | `/api/class4` |
| `VITE_API_SESSION_REDIS` | spring-ai2-alibaba-example-session-memory-redis | 8085 | `/api/class5` |
| `VITE_API_SESSION_MYSQL` | spring-ai2-alibaba-example-session-memory-mysql | 8086 | `/api/class6` |
| `VITE_API_TOOLS` | spring-ai2-alibaba-example-tools | 8087 | `/api/class7` |
| `VITE_API_MCP_SERVER` | mcp-server | 8088 | `/api/class8/server` |
| `VITE_API_MCP_CLIENT` | mcp-client | 8089 | `/api/class8/client` |
| `VITE_API_MCP_INVOKE` | mcp-invoke | 8090 | `/api/class8/invoke` |
| `VITE_API_VECTOR` | spring-ai2-alibaba-example-vector | 8091 | `/api/class9` |
| `VITE_API_SKILL` | spring-ai2-alibaba-example-skill | 8092 | `/api/class10` |
| `VITE_API_MILVUS` | spring-ai2-alibaba-example-milvus | 8093 | `/api/class11` |
| `VITE_API_DECISION` | spring-ai2-alibaba-example-decision | 8094 | `/api/class12`（未配置时默认使用此前缀） |
| `VITE_API_SIMPLE_RAG` | spring-ai2-alibaba-example-simple-rag | 8095 | `/api/class13`（未配置时默认使用此前缀） |
| `VITE_API_COMPLIANCE` | spring-ai2-alibaba-example-bailian-agent | 8096 | `/api/class14`（未配置时默认使用此前缀） |
| `VITE_API_MULTIMODAL` | spring-ai2-alibaba-example-multimodal | 8097 | `/api/class15`（未配置时默认使用此前缀） |
| `VITE_API_EVALUATION` | spring-ai2-alibaba-example-evaluation | 8098 | `/api/class16`（未配置时默认使用此前缀） |
| `VITE_API_SANDBOX` | spring-ai2-alibaba-example-sanbox | 8099 | `/api/class17`（未配置时默认使用此前缀） |
| `VITE_API_ES_RAG` | spring-ai2-alibaba-example-elasticsearch-rag | 8100 | `/api/class18`（未配置时默认使用此前缀） |
| `VITE_API_SQL` | spring-ai2-alibaba-example-sql | 8101 | `/api/class19`（未配置时默认使用此前缀） |
| `VITE_API_NL2SQL` | spring-ai2-alibaba-example-nl2sql | 8102 | `/api/class20`（未配置时默认使用此前缀） |
| `VITE_API_OBSERVABILITY` | spring-ai2-alibaba-example-observability | 8103 | `/api/class21`（未配置时默认使用此前缀） |
| `VITE_API_MCP_AUTH` | spring-ai-alibaba-mcp-example-auth-client | 8104 | `/api/class22`（未配置时默认使用此前缀） |

接口前缀与页面路由一一对应：页面 `/class1` 调用 `/api/class1/...`，代理转发时会去掉 `/api/classN`，后端收到的仍是 `/chat/sync` 这类原始路径。课程 8 的三个工程共用 `class8` 前缀，用 `server` / `client` / `invoke` 区分。

代理前缀与端口在 `vite.config.ts` 的 `backends` 中定义，新增课程时三处（页面路由、`backends`、`.env.development`）需同步修改。

## 前后端模块对应关系

| 前端路由 | 页面 | 后端接口（共 143 个） |
|---|---|---|
| `/class1` | 基础聊天 | 7 个：`/chat/sync`、`/chat/stream`、`/chat/stream-response`、`/chat/stream-chat-response`、`/chat/advisor`、`/chat/trace`、`/chat/trace/stream` |
| `/class2` | 提示词与模板 | 8 个：`/prompt/{system,user,template,compare}` 及其 `/stream` 版本 |
| `/class3` | 结构化输出 | 5 个：`/structured/{bean,list,map,native,converter}` |
| `/class4` | 内存会话 | 5 个：`/memory/chat`、`/memory/chat/stream`、`/memory/history`、`/memory/sessions`、`/memory/clear` |
| `/class5` | Redis 会话 | 4 个：`/memory/redis/chat/stream`、`/memory/redis/history`、`/memory/redis/sessions`、`/memory/redis/clear` |
| `/class6` | MySQL 会话 | 4 个：`/memory/mysql/chat/stream`、`/memory/mysql/history`、`/memory/mysql/sessions`、`/memory/mysql/clear` |
| `/class7` | 工具调用 | 6 个：`/tools/{weather,date,order}` 及其 `/stream` 版本 |
| `/class8` | MCP | 26 个：Server 工程 7 个（工具/资源/提示词 6 个 + 存活探针 1 个）、Client 11 个（对话与降级 5 个 + 协议层工具/资源/提示词 6 个）、Invoke 8 个（本地/stdio/SSE/StreamHTTP 流式 + 工具清单 + 会话列表/活动视图/清空） |
| `/class9` | 向量检索 | 5 个：`/vector/add`、`/vector/search`、`/vector/similarity`、`/vector/redis/add`、`/vector/redis/search` |
| `/class10` | 技能 Skill | 7 个：`/skill/list`、`/skill/detail`、`/skill/search`、`/skill/prompt`、`/skill/chat`、`/skill/chat/stream`、`/skill/chat/plain` |
| `/class11` | Milvus 向量库与 RAG | 13 个：`/milvus/stats`、`/milvus/collection`（GET Schema/POST/DELETE）、`/milvus/documents`（GET/POST/DELETE）、`/milvus/documents/{id}`（GET/PUT/DELETE）、`/milvus/documents/seed`、`/milvus/search`、`/milvus/rag/prompt`、`/milvus/rag/chat`、`/milvus/rag/chat/stream` |
| `/class12` | DecisionModel 抉择模型 | 3 个：`/decision/meta`、`/decision/sample`、`/decision/triage` |
| `/class13` | Redis Simple RAG | 5 个：`/simple-rag/{meta,prompt}`、`/simple-rag/documents/ingest`、`/simple-rag/retrieve`、`/simple-rag/ask` |
| `/class14` | 百炼应用三件套 | 10 个：`/bailian/agent/{meta,prompt,stream,stream-raw}`、`/bailian/document/{analyze,analyze-url}`、`/bailian/knowledge/{import,generate}` |
| `/class15` | 多模态 | 4 个：`/multimodal/{meta,image,tts,transcription}` |
| `/class16` | 质量评估 | 5 个：`/ai/evaluation/{sa/relevancy,sa/fact-checking,saa/answer-relevancy,saa/answer-correctness,saa/answer-faithfulness}` |
| `/class18` | Elasticsearch 混合检索 RAG | 12 个：`/es/index`、`/es/rag/prompt`、`/es/documents`（POST 新增 / search 检索 / DELETE 删除）、`/es/retriever/{hybrid,hyde}`、`/es/transform/hyde`、`/es/rerank`、`/es/rag/{chat,chat/stream}`、`/es/hyde/chat/stream`、`/es/component/chat/stream` |
| `/class21` | 可观测性 | 7 个：`/observability/{chat/stream,tools/stream,embedding,embedding/generic,image/generate,observation/events}`、`/custom/observation/chat` |
| `/class20` | NL2SQL 完整链路 | 8 个：`/nl2sql/vector/tables`、`/nl2sql/vector/documents`、`/nl2sql/vector/init?tables=...`、`/nl2sql/vector/evidence`、`/nl2sql/vector/search`、`/nl2sql/vector/delete?id=...`、`/nl2sql/simple?question=...`、`/nl2sql/chat?question=...` |

| `/class22` | MCP 鉴权双模式 | 3 个：`GET /auth/modes`、`GET /auth/tools?mode=...`、`POST /auth/chat` |

旧地址 `/chat`、`/prompt`、`/structured`、`/memory*`、`/tools`、`/mcp`、`/vector`、`/skill`、`/simple-rag`、`/compliance`、`/multimodal`、`/evaluation` 保留为重定向，访问后自动跳到对应 `/classN`。

## 页面设计与交互

- **预置参数**：每页默认填入可直接运行的问题/会话 ID，并提供快捷问题按钮，无需查 `api.http`。
- **流式渲染**：`src/api/request.ts` 的 `streamGet` 用 `fetch` + `TextDecoder` 解析 SSE 的 `data:` 行，逐字追加；提供「停止」按钮（`AbortController`）。
- **结果展示**：对话用气泡列表；结构化结果/历史/会话/向量检索用 `ResultTable` 表格或 JSON 代码块。
- **操作按钮**：会话页提供「查历史」「列用户会话」「清空会话」（破坏性操作二次确认）；向量页提供「写入示例文档」「检索」；MCP 页显示当前可用性并可刷新。
- **技能页**：左侧是技能清单（只显示 name + description，可检索），点击才加载 SKILL.md 正文并渲染 Markdown；「查看注入系统提示的技能清单」展示模型实际看到的文本；右侧对话可在「带技能」与「无技能对照」之间切换，同一提问对比输出结构差异。
- **课程14 三工作区**：
  - **应用审核**：左侧提交文本与样例；右侧流式渲染应用返回的合规报告。
  - **长文档分析**：上传 PDF / Word / TXT 或输入公网 URL，由 qwen-long 生成摘要或回答。
  - **云端知识库**：导入示例 PDF 到 DashScope 云端知识库，再进行流式检索问答。
  - 三个工作区共用 `/api/class14` 代理；应用审核解析 `meta / delta / done / error` 命名事件。
- **模块化**：`views/` 每课程一页，`components/` 为复用组件（`ChatPanel`、`MessageList`、`SessionBar`、`ResultTable`、`LoadingState`、`ErrorTip`），`api/courses/` 按课程封装请求实例。

## 常见问题

- **流式无内容**：确认后端流式接口 `produces=text/event-stream` 且返回 `Flux<String>`；浏览器直接访问后端地址应看到 `data: ...` 分片。
- **CORS / 控制台 `Access-Control-Allow-Origin` 报错**：说明请求绕过了 Vite 代理直接打到了后端端口。检查 `.env.development` 是否被改回 `http://localhost:8081` 这类绝对地址，以及 `vite.config.ts` 中是否有对应 `/api/*` 代理；改完需重启 `npm run dev`（代理配置不热更新）。若必须直连后端，则需在对应 Spring Boot 工程配置 `addCorsMappings` 放行 `http://localhost:5173`。
- **生产部署**：`npm run build` 后同样使用 `/api/*` 相对路径，需由 Nginx 等反向代理按上表转发到各后端端口，或改用绝对地址并配置后端 CORS。
- **API Key 未设**：所有模型接口依赖 `AI_DASHSCOPE_API_KEY`，课程 14 未设置时后端会启动失败；页面顶部会显示连接错误。
- **MCP 未启动**：`mcp-client` 配置为惰性连接，Server 未启动时应用仍可启动并走本地降级；页面「MCP 状态」会提示当前情况。
- **技能清单为空**：后端启动日志会打印实际扫描的 `技能目录`；`./skills` 相对路径按模块根目录解析，与启动目录无关（IDE 从仓库根目录启动也能找到）。目录不存在时日志有 WARN，可用 `SKILL_PROJECT_DIR` 或 `--skill.project-dir=/abs/path/skills` 覆盖。技能名必须是小写短横线，否则扫描器校验不通过会被跳过。
