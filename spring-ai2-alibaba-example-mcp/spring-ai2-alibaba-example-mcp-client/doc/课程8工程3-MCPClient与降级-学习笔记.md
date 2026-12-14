# 课程8工程3：本地 MCP Client 与 Server 未启动时降级 学习笔记

## 1. 课程目标与知识点

- **MCP Client**：`spring-ai-starter-mcp-client` 根据 yaml 中的连接配置自动创建 `McpSyncClient`，让模型可以调用远端 MCP Server 暴露的工具。
- **SyncMcpToolCallbackProvider**：Spring AI 自动配置把 `List<McpSyncClient>` 转换成 `ToolCallbackProvider`，再通过 `ChatClient.builder(model).defaultToolCallbacks(provider)` 注册给模型。提供器在**每次请求**时展开工具列表（`DefaultChatClientUtils` 调 `provider.getToolCallbacks()`），所以服务端上下线可以在下一次请求被感知。
- **惰性连接**：`spring.ai.mcp.client.initialized: false`，启动阶段不与 Server 握手，类似 Dubbo 的 `check=false`；第一次真正列工具时才连接。这是"Server 没启动也能启动 Client"的关键。
- **MODERN 不可达冷却**：Spring AI 2.1 新增 2026-07-28 协议（`protocol: MODERN`），`spring.ai.mcp.client.modern.unreachable-cool-down` 默认 30s：Server 不可达时冷却期内不再联系它，它的工具被排除，但**不影响其它连接和本地工具**。本工程连的工程2 Server 是默认 LEGACY STREAMABLE，所以该项作为知识点保留；Controller 用应用层的 30s 冷却实现同等效果。
- **条件 Bean / ObjectProvider**：`ObjectProvider<T>` 允许 Bean 不存在时安全返回 `null`；`mcp.enabled` 业务开关（配合 `@Value`）可在不删依赖的情况下整体关闭 MCP 装配。二者共同保证"缺 MCP 依赖也不影响启动"。
- **本地降级**：`@Tool` 方法的本地工具 `getWeatherLocal`，配合两个 ChatClient（MCP+本地 / 仅本地），由 Controller 探测后选择路径。

## 2. 依赖与版本

| 依赖 | 作用 |
|---|---|
| `spring-boot-starter-webmvc` 4.2.0 | Web MVC（Boot 4 中 starter 名为 webmvc） |
| `com.alibaba.cloud.ai:spring-ai-alibaba-starter-dashscope` 2.1.0.1 | 自动装配 `DashScopeChatModel` |
| `org.springframework.ai:spring-ai-starter-mcp-client` 2.1.0 | MCP 客户端自动配置、`SyncMcpToolCallbackProvider` |
| 三个 BOM（spring-ai / alibaba / alibaba-extensions） | 统一版本，依赖不写 version |

## 3. 配置逐项讲解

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
        type: SYNC
        request-timeout: 30s            # Server 不可达时首次探测最长等待
        initialized: false              # 第一层：惰性连接，启动不握手
        toolcallback:
          enabled: true
        modern:
          unreachable-cool-down: 30s    # MODERN 连接才生效的不可达冷却（知识点）
        streamable-http:
          connections:
            local-server:               # 连接名，对应工程2 Server（8088）
              url: http://localhost:8088
server:
  port: 8089
mcp:
  enabled: true                         # 业务侧总开关，false 时完全不装 MCP 工具
```

- `enabled/type/request-timeout/initialized/toolcallback` 来自 `McpClientCommonProperties`，前缀 `spring.ai.mcp.client`。
- `unreachable-cool-down` 来自 `McpClientModernProperties`（前缀 `spring.ai.mcp.client.modern`），源码默认 30 秒；只对 `protocol: MODERN` 的连接生效。
- 连接配置来自 `McpStreamableHttpClientProperties`：`connections.<名字>.url`、可选 `endpoint`、`protocol`（不写为 LEGACY）、`client-scope`、`listen`。与工程2 Server 保持一致，故不写 `protocol: MODERN`。

## 4. 核心代码讲解与三层降级流程

| 文件 | 作用 |
|---|---|
| `McpClientApplication.java` | 启动类 |
| `tools/LocalFallbackTools.java` | `@Tool(name="getWeatherLocal")` 本地模拟天气工具 |
| `config/AiConfiguration.java` | 声明 `mcpChatClient`（MCP+本地）与 `localChatClient`（仅本地） |
| `controller/McpClientController.java` | `/client/chat`、`/client/chat/mcp-only`、`/client/status` |

```text
请求 GET /client/chat?question=...
        |
        v
[第一层] initialized:false —— 启动阶段不连 Server，Client 永远能起来
        |
        v
[第二层] mcp.enabled + ObjectProvider<SyncMcpToolCallbackProvider>
        |        Bean 不存在 / 开关关闭 ------------------> 直接走本地
        v
probeMcp(): provider.getToolCallbacks() 触发惰性连接（失败则记 30s 冷却）
        |
        +-- 成功：mcpChatClient（注册 MCP 工具 + getWeatherLocal 兜底）
        |         若模型调用再抛异常 -> markUnreachable -> 本地
        |
        +-- 失败/冷却中：localChatClient（只注册 getWeatherLocal）
                          -> 返回本地模拟天气，回答不中断

GET /client/chat/mcp-only：跳过本地降级，直接调用 MCP；不可达时返回明确错误文字
GET /client/status：输出开关、McpSyncClient 数量、isInitialized 计数、工具数、当前策略、冷却剩余时间
```

`mcpChatClient` 的 system 提示词写"优先 MCP、失败才本地"；`mcp-only` 用请求级 system 覆盖为"必须 MCP"，便于对比。两个 ChatClient 都用 `@Resource(name=...)` 按名注入，避免多 Bean 冲突。

工具名刻意不同：MCP 是 `getWeatherForecast`，本地是 `getWeatherLocal`。MCP 工具会被自动加连接名前缀（`DefaultMcpToolNamePrefixGenerator`），同名工具在两套 provider 同时注册时会被校验为冲突并导致请求失败。

## 5. api.http 使用

先 `export AI_DASHSCOPE_API_KEY=...`，设置 `JAVA_HOME` 后用 `./mvnw spring-boot:run` 启动 Client（8089），再在 IDE HTTP Client 执行 `api.http`：

1. `/client/status` 看开关和策略；
2. **Server 未启动时** `/client/chat`：应正常返回"多云 22℃（本地内置演示数据）"， status 中 `mcpAvailable=false`、`activeStrategy=本地工具`；
3. `/client/chat/mcp-only`：应返回"MCP 不可达..."说明；
4. 启动工程2 Server（8088）后重试 2、3，`activeStrategy` 切换为 MCP，本地日志打印 `getWeatherForecast 被调用`。

## 6. 过程问题与解决

| 现象 / 疑问 | 原因 | 解决 |
|---|---|---|
| 直接注入 `ToolCallbackProvider` 会冲突 | MCP 自动配置也提供了一个同类型 Bean | 本地工具在 `AiConfiguration` 中用私有方法构造 `MethodToolCallbackProvider`，不作为 Bean 暴露 |
| Server 未启动时会不会卡在启动阶段 | 默认 `initialized: true` 会做 initialize 握手 | 设置 `initialized: false`，连接推迟到首次列工具 |
| Server 不可达时每个请求都等 30 秒 | 每次 `getToolCallbacks()` 都尝试重连 | Controller 记录 `lastUnreachableAt`，30 秒冷却期内直接走本地 |
| MODERN 冷却配置在工程2 Server 上无效 | 工程2 Server 是 LEGACY STREAMABLE，MODERN 属性只对 `protocol: MODERN` 连接生效 | 保留配置作为知识点，应用层用同样 30s 冷却兜底；如需实测 MODERN，双方连接都加 `protocol: MODERN` |
| 工具名重复 | 两个 provider 注册同名工具会触发 `validateToolCallbacks` 冲突 | 本地工具取名 `getWeatherLocal`，与 `getWeatherForecast` 区分 |

## 7. 避坑实践

- `initialized: false` 只保证**启动不失败**，不代表调用时不需要 Server；真正发起工具发现/调用时 Server 必须在线，否则走本地降级。
- `request-timeout: 30s` 是首次探测的最坏等待时间；演示时若想更快看到降级，可临时调小（如 5s）。
- `@Tool` 来自 `org.springframework.ai.tool.annotation.Tool`，MCP Server 端用的是 `org.springframework.ai.mcp.annotation.McpTool`，两者不要混用。
- `/client/status` 的探测会触发惰性连接，Server 未启动时首次调用可能等待 30 秒；冷却期内则立即返回。
- 中文 `question` 直接拼 URL 在 curl 下可能 400，用 `curl -G --data-urlencode` 或 IDE HTTP Client 自动编码。

## 8. 验收记录

- 环境：JDK 21（`/Users/liurenkui/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home`）。
- `export JAVA_HOME=... && ./mvnw -q clean compile`：**通过**（exit code 0，无警告/错误输出）。
- 编译产物：`target/classes/com/lrk/McpClientApplication.class`、`config/AiConfiguration.class`、`controller/McpClientController.class`、`tools/LocalFallbackTools.class`、`application.yaml`。
- 按要求**未启动应用**；运行时验收步骤见第 5 节，需在设置 `AI_DASHSCOPE_API_KEY` 后由使用者执行：先单独启动 Client 验证本地降级可回答，再启动 Server（8088）验证切换为 MCP 工具。
