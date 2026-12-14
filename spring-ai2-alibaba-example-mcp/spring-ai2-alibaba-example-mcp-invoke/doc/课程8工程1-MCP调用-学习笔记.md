# 课程8工程1：本地 MCP 工具调用 + 外部 MCP 服务调用（SSE / Streamable HTTP）学习笔记

## 1. 课程目标与知识点

- **本地工具**：用 `@Tool` / `@ToolParam` 声明普通 Spring Bean 方法，`ToolCallbacks.from(localTools)`（位于 `org.springframework.ai.support`）转成 `ToolCallback[]`，再用 `ChatClient.Builder.defaultToolCallbacks(...)` 注册。模型在推理时自主决定是否调用。
- **外部 MCP 服务**：`spring-ai-starter-mcp-client` 按 yaml 配置自动创建 `McpSyncClient`，由 `SyncMcpToolCallbackProvider` 把远端工具包装成本地可调用的 `ToolCallback`，注册给 `ChatClient` 后，工具定义随请求发给大模型，模型发起调用时再由 SDK 通过 MCP 协议请求远端执行。
- **SSE vs Streamable HTTP**：
  - SSE（Server-Sent Events）：客户端建立长连接接收服务端事件，再通过 HTTP POST 回传消息；需要两个端点，配置上拆成 `url` + `sse-endpoint`。**SSE 传输自 MCP 2.0 起已被废弃（deprecated）**，新项目优先用 Streamable HTTP。
  - Streamable HTTP：单个 `/mcp` 端点同时承载请求与响应（可返回 JSON 或流），配置拆成 `url` + `endpoint`。本工程两种都配置，便于对照教学。
- **url 与端点拆分**：`url` 只写服务根地址（如 `http://localhost:9000`），`sse-endpoint: /sse` 与 `endpoint: /mcp` 单独写；把端点拼进 `url` 会导致二次拼接而 404。
- **工具名前缀**：Spring AI 2.1.0 默认用 `DefaultMcpToolNamePrefixGenerator`，工具名保持原名；多连接出现重名时自动加 `alt_1_` / `alt_2_` 前缀避免冲突。旧版本常见的“`<连接名>_<工具名>`”前缀不再是默认行为。可通过自定义 `McpToolNamePrefixGenerator` 改前缀规则。
- **McpToolFilter**：`BiPredicate<McpConnectionInfo, McpSchema.Tool>`，按连接信息或工具定义过滤工具。注意 `SyncMcpToolCallbackProvider.getToolCallbacks()` 会先对**所有传入的客户端**执行 `listTools()` 再过滤工具，因此若要彻底隔离某个不可达连接，应像本工程 `AiConfiguration.clientsOf()` 那样**先过滤客户端列表**，再构建 provider；`McpToolFilter` 适合在客户端都在线时做细粒度工具筛选。

## 2. 依赖与版本

| 依赖 | 作用 |
|---|---|
| `spring-boot-starter-webmvc` 4.2.0 | Web MVC（Boot 4 中 starter 名为 webmvc） |
| `com.alibaba.cloud.ai:spring-ai-alibaba-starter-dashscope` 2.1.0.1 | DashScope 原生 starter，自动装配 `DashScopeChatModel` |
| `org.springframework.ai:spring-ai-starter-mcp-client` 2.1.0 | MCP 客户端自动装配：创建 SSE / StreamHTTP 连接、`McpSyncClient`、`SyncMcpToolCallbackProvider` |
| `spring-ai-bom` 2.1.0 / `spring-ai-alibaba-bom` 2.1.0.1 / `spring-ai-alibaba-extensions-bom` 2.1.0.1 | 三个 BOM 必须同时 import，依赖不写 version |

## 3. 配置逐项讲解（`application.yaml`）

```yaml
spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}   # 只从环境变量读，禁止硬编码
      chat:
        model: qwen-plus
    mcp:
      client:
        enabled: true
        type: sync                       # 全部连接统一 SYNC，不能与 ASYNC 混用
        initialized: false               # 惰性连接：服务不在线也能启动
        request-timeout: 30s             # 握手/工具调用超时
        sse:
          connections:
            external-sse:                # 连接名，会体现在 clientInfo().name() 中
              url: http://localhost:9000
              sse-endpoint: /sse
        streamable-http:
          connections:
            external-http:
              url: http://localhost:9001
              endpoint: /mcp

server:
  port: 8090
```

- `initialized: false` 类似 Dubbo 的 `check=false`：启动阶段不与远端握手，避免外部服务未启动时应用起不来；第一次真正调用工具时才初始化连接（惰性）。
- 连接名（`external-sse` / `external-http`）会成为 `clientInfo().name()` 的后缀，格式为“客户端名 - 连接名”，本工程据此在 `AiConfiguration.clientsOf()` 中按连接挑选客户端。
- `request-timeout: 30s` 给首次握手留出余量；服务不可达时接口按此时长失败，Controller 再转成可读提示。

## 4. 核心代码讲解

- `McpInvokeApplication`：标准 Spring Boot 启动类。
- `tools/LocalTools`：`getLocalWeather(city)` 用 `@Tool` 声明为工具，`@ToolParam` 补充参数说明（模型据此判断传什么参数），返回模拟天气文本。
- `config/AiConfiguration`：
  - `localChatClient`：只注册本地 `ToolCallbacks.from(localTools)`，对应 `/mcp/local`。
  - `mcpChatClient`：本地工具 + `new SyncMcpToolCallbackProvider(mcpSyncClients)`，即所有 MCP 连接的工具全集，供需要“全量工具”的场景直接注入使用。
  - `sseChatClient` / `streamableChatClient`：本地工具 + 按连接名过滤后的 provider，分别对应 `/mcp/sse` 与 `/mcp/streamable`，保证一条外部服务不可达时不会拖累另一条。
  - 关键写法：只在 Bean 里**注册 provider**，不提前调用 `getToolCallbacks()`，这样每次请求重新发现工具，服务端上下线可被感知。
- `controller/McpInvokeController`：
  - `GET /mcp/local`：本地工具调用；异常时提示检查 `AI_DASHSCOPE_API_KEY`。
  - `GET /mcp/sse`：用 SSE 连接工具；连接失败返回 `【SSE MCP 服务不可用】...`，不抛 500。
  - `GET /mcp/streamable`：用 StreamHTTP 连接工具；错误提示同上。
  - `GET /mcp/tools`：遍历 `List<McpSyncClient>`，输出 `connectionCount` 与按连接分组的 `tools`（失败时输出 `error`）；因 `listTools()` 会触发惰性握手，加 5 秒超时保护。
  - 用 `@Resource(name = "...")` 按名称注入多个 `ChatClient`，避免类型注入冲突。

## 5. api.http 使用

设置 `AI_DASHSCOPE_API_KEY` 后启动应用（8090），在 IDE HTTP Client 执行 `api.http`。中文 `question` 由 IDE 自动编码；若用 curl，请用 `curl -G --data-urlencode 'question=北京天气怎么样'`。外部服务未启动时，`/mcp/local` 仍正常；另两个接口返回明确提示而非 500。

## 6. 过程问题与解决

| 现象 | 原因 | 解决 |
|---|---|---|
| 编译报“找不到 `org.springframework.ai.tool.ToolCallbacks`” | Spring AI 2.1.0 中该工具类实际在 `org.springframework.ai.support` 包下 | 改用 `org.springframework.ai.support.ToolCallbacks.from(...)` |
| 多个 `ChatClient` 注入冲突 | 按类型注入时容器里有 4 个 `ChatClient` Bean | 用 `@Resource(name = "...")` 按名称注入 |
| SSE 服务未启动时，调用 StreamHTTP 接口也失败 | `SyncMcpToolCallbackProvider` 会对传入的所有客户端执行 `listTools()`，`McpToolFilter` 只过滤工具不过滤客户端 | 先用 `clientsOf()` 过滤客户端列表，再构建各自 provider |
| 外部服务不可达导致 `/mcp/tools` 长时间无响应 | `initialized: false` 下 `listTools()` 会触发握手并等待 `request-timeout` | 用守护线程池 + 5 秒超时，超时返回说明信息 |
| 文档称“工具名默认带连接名前缀” | 那是旧版本行为；2.1.0 默认 `DefaultMcpToolNamePrefixGenerator` 保留原名、重名加 `alt_N_` | 按 2.1.0 源码更正文档 |

## 7. 避坑实践

- SSE 已废弃：新服务优先 Streamable HTTP；本工程保留 SSE 配置仅是教学对照。
- `url` 与端点必须拆分，别写成 `url: http://localhost:9000/sse` 又配 `sse-endpoint: /sse`。
- 所有 MCP 连接必须同为 `sync` 或同为 `async`，不能混用；本工程用 `type: sync` + `List<McpSyncClient>`。
- 不要在 Bean 创建阶段固化工具列表，否则服务端上下线感知不到。
- 密钥只走环境变量，禁止写进 `application.yaml`。

## 8. 验收记录

- JDK：`/Users/liurenkui/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home`，显式设置 `JAVA_HOME`。
- `export JAVA_HOME=...; cd <工程目录> && ./mvnw -q clean compile`：通过（编译结果见交付报告）。
- 未启动应用（按要求仅编译验证）；外部 9000/9001 服务未启动时接口的错误提示行为由 Controller 的 try/catch 保证。
