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

接口基址集中在 `.env.development`，按规划端口映射：

| 变量 | 后端工程 | 端口 |
|---|---|---|
| `VITE_API_CHAT` | spring-ai2-alibaba-example-chat | 8081 |
| `VITE_API_PROMPT` | spring-ai2-alibaba-example-prompt | 8082 |
| `VITE_API_STRUCTURED` | spring-ai2-alibaba-example-structured-output | 8083 |
| `VITE_API_SESSION` | spring-ai2-alibaba-example-session-memory | 8084 |
| `VITE_API_SESSION_REDIS` | spring-ai2-alibaba-example-session-memory-redis | 8085 |
| `VITE_API_SESSION_MYSQL` | spring-ai2-alibaba-example-session-memory-mysql | 8086 |
| `VITE_API_TOOLS` | spring-ai2-alibaba-example-tools | 8087 |
| `VITE_API_MCP_SERVER` | mcp-server | 8088 |
| `VITE_API_MCP_CLIENT` | mcp-client | 8089 |
| `VITE_API_MCP_INVOKE` | mcp-invoke | 8090 |
| `VITE_API_VECTOR` | spring-ai2-alibaba-example-vector | 8091 |

## 前后端模块对应关系

| 前端路由 | 页面 | 后端接口示例 |
|---|---|---|
| `/chat` | 基础聊天 | `/chat/sync`、`/chat/stream` |
| `/prompt` | 提示词与模板 | `/prompt/system`、`/prompt/compare`、`/prompt/template` |
| `/structured` | 结构化输出 | `/structured/bean`、`/structured/list`、`/structured/map`、`/structured/converter` |
| `/memory` | 内存会话 | `/memory/chat(/stream)`、`/memory/history`、`/memory/clear`、`/memory/sessions` |
| `/memory-redis` | Redis 会话 | `/memory/redis/*` 同上四接口 |
| `/memory-mysql` | MySQL 会话 | `/memory/mysql/*` 同上四接口 |
| `/tools` | 工具调用 | `/tools/weather`、`/tools/date`、`/tools/order`、`/tools/db` |
| `/mcp` | MCP | `/client/chat`、`/client/chat/mcp-only`、`/client/status`、`/mcp/local` |
| `/vector` | 向量检索 | `/vector/add`、`/vector/search`、`/vector/similarity`、`/vector/redis/*` |

## 页面设计与交互

- **预置参数**：每页默认填入可直接运行的问题/会话 ID，并提供快捷问题按钮，无需查 `api.http`。
- **流式渲染**：`src/api/request.ts` 的 `streamGet` 用 `fetch` + `TextDecoder` 解析 SSE 的 `data:` 行，逐字追加；提供「停止」按钮（`AbortController`）。
- **结果展示**：对话用气泡列表；结构化结果/历史/会话/向量检索用 `ResultTable` 表格或 JSON 代码块。
- **操作按钮**：会话页提供「查历史」「列用户会话」「清空会话」（破坏性操作二次确认）；向量页提供「写入示例文档」「检索」；MCP 页显示当前可用性并可刷新。
- **模块化**：`views/` 每课程一页，`components/` 为复用组件（`ChatPanel`、`MessageList`、`SessionBar`、`ResultTable`、`LoadingState`、`ErrorTip`），`api/courses/` 按课程封装请求实例。

## 常见问题

- **流式无内容**：确认后端流式接口 `produces=text/event-stream` 且返回 `Flux<String>`；浏览器直接访问后端地址应看到 `data: ...` 分片。
- **CORS**：后端接口需允许来自 `http://localhost:5173` 的跨域（本项目演示接口一般无跨域限制；如加安全配置需显式放行）。
- **API Key 未设**：所有模型接口依赖 `AI_DASHSCOPE_API_KEY`，未设置会返回后端错误，页面顶部会显示错误提示。
- **MCP 未启动**：`mcp-client` 配置为惰性连接，Server 未启动时应用仍可启动并走本地降级；页面「MCP 状态」会提示当前情况。
