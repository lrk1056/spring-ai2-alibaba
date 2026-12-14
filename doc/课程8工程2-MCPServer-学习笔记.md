# 课程8工程2：本地 MCP Server 学习笔记

## 1. 课程目标与知识点

- MCP Server：把 Spring Bean 中的普通 Java 方法暴露为 MCP 工具，供 MCP Client（如 Claude Desktop、MCP Inspector、本课程的 mcp-client 工程）通过标准协议发现和调用。
- `@McpTool` / `@McpToolParam`：Spring AI 2.1 的注解，包名为 `org.springframework.ai.mcp.annotation`。标注在方法与参数上，由 `annotation-scanner` 扫描注册为 MCP 工具；`generateOutputSchema=true` 会为返回值生成输出 schema。
- 传输协议：`STREAMABLE`（Streamable HTTP，Spring AI 2.x 推荐）、`SSE`（Server-Sent Events，自 2.0 起废弃）、`STDIO`（标准输入输出，适用于本地进程通信）。Web 工程中选 `STREAMABLE`。
- 服务端点：`POST /mcp`，是 MCP 协议的 JSON-RPC 入口，完成 initialize、tools/list、tools/call 等握手与调用；不是普通 REST 业务接口。
- 同步/异步：`type: SYNC` 表示工具方法同步执行；异步场景可切 `ASYNC`。
- 存活探针：`GET /mcp/health` 返回固定 JSON，便于 Client 或前端在调用工具前判断服务是否就绪。

## 2. 依赖与版本

| 依赖 | 作用 |
|---|---|
| `org.springframework.ai:spring-ai-starter-mcp-server-webmvc` 2.1.0 | MCP Server starter，提供注解扫描、`/mcp` 端点与自动配置 |
| `org.springframework.boot:spring-boot-starter-webmvc` 4.2.0 | Boot 4 的 Web MVC starter（Boot 4 中不再叫 starter-web） |
| `spring-ai-bom` 2.1.0 / `spring-ai-alibaba-bom` 2.1.0.1 / `spring-ai-alibaba-extensions-bom` 2.1.0.1 | 三个 BOM 按模板保留，统一版本管理 |
| lombok / fastjson2 / guava / hutool | 按课程模板保留的工具库 |

说明：本工程是纯 MCP Server，不调用大模型，因此没有引入 DashScope starter，也不需要设置 `AI_DASHSCOPE_API_KEY`。mcp-server-webmvc starter 中排除了旧的 `spring-boot-starter-web`，显式保留 Boot 4 的 `spring-boot-starter-webmvc`，避免两套 Web starter 混用。

## 3. 配置逐项讲解

```yaml
spring:
  ai:
    mcp:
      server:
        enabled: true                 # 启用 MCP Server 自动配置
        name: mcp-server               # 服务端标识
        version: 1.0.0                 # 服务端版本
        type: SYNC                     # 同步工具调用（SYNC | ASYNC）
        instructions: "提供模拟天气查询与订单查询工具（演示数据）"
        annotation-scanner:
          enabled: true                # 扫描 @McpTool 标注的方法
        protocol: STREAMABLE           # Streamable HTTP；SSE 自 2.0 起废弃
server:
  port: 8088
```

- `protocol` 必须和客户端一致；本工程用 `STREAMABLE`，对应端点 `POST /mcp`。旧教程常见的 `sse`/`http` 写法在 Spring AI 2.1 中已不是推荐项。
- `annotation-scanner.enabled=true` 是关键：不开时 `@McpTool` 方法不会被注册，客户端 `tools/list` 看不到任何工具。
- `instructions` 会作为服务端能力说明返回给客户端，可帮助模型理解这组工具的用途。

## 4. 核心代码讲解

- `McpServerApplication.java`：标准 `@SpringBootApplication` 启动类，负责拉起内嵌 Web 容器并触发 MCP 自动配置。
- `tools/WeatherMcpTools.java`：`@Component` + `@McpTool(name="getWeatherForecast", ..., generateOutputSchema=true)`，参数为 `@McpToolParam(description="城市名称...") String city`，返回模拟天气字符串。日志用 Lombok `@Slf4j`。
- `tools/OrderMcpTools.java`：同样用 `@McpTool(name="queryOrder", ...)` 暴露订单查询，返回固定 JSON 字符串（订单号、状态、金额、币种、商品），不查数据库，保持示例简单。
- `controller/HealthController.java`：普通 `@RestController`，`GET /mcp/health` 返回 `Map.of("status", "UP", "server", "mcp-server")`，序列化后即 `{"status":"UP","server":"mcp-server"}`。

两个工具类无需在配置类中显式注册为 Bean：`@Component` 已被 Spring 扫描，`annotation-scanner` 会读取 Bean 上的 `@McpTool` 方法。

## 5. 知识点详解：MCP Server 注解与协议

### 5.1 核心类型

| 类型 | 所属包 | 作用与使用场景 | 常用成员/方法 |
|---|---|---|---|
| `@McpTool` | `org.springframework.ai.mcp.annotation` | 把一个 Bean 方法暴露为 MCP 工具 | `name()`、`description()`、`generateOutputSchema()` |
| `@McpToolParam` | 同上 | 描述工具参数 | `description()`、`required()` |
| `McpServerProperties` | `org.springframework.ai.mcp.server.common.autoconfigure.properties` | 绑定 `spring.ai.mcp.server.*` 配置 | `enabled`、`name`、`version`、`type`、`protocol`、`instructions` |
| `McpServerProperties.ServerProtocol` | 同上（嵌套枚举） | 传输协议枚举 | `STREAMABLE`、`SSE`、`STDIO` |
| `McpSchema` | `io.modelcontextprotocol.spec` | MCP 协议消息模型 | `Tool`、`CallToolRequest`、`CallToolResult`、`Implementation` |
| `McpSyncServer` | `io.modelcontextprotocol.server` | 同步 MCP 服务端；由 starter 创建 | `addTool(...)`、`notifyToolsListChanged()`、`close()` |
| `@Component` / `@Slf4j` | Spring / Lombok | 注册工具 Bean、生成日志对象 | `@Component` 让扫描器发现类；`log.info(...)` |

### 5.2 注解参数

| 参数 | 类型 | 默认值 | 说明 |
|---|---|---|---|
| `@McpTool.name` | `String` | 方法名 | 客户端 `tools/list` 看到的工具名；同一 Server 内必须唯一 |
| `@McpTool.description` | `String` | `""` | 给模型看的用途说明；写得越具体越容易被选中 |
| `@McpTool.generateOutputSchema` | `boolean` | `false` | 为返回值生成 output schema；返回结构复杂时建议开启 |
| `@McpToolParam.description` | `String` | `""` | 参数含义，进入 input schema |
| `@McpToolParam.required` | `boolean` | `true` | 是否必填；非必填参数 Java 侧仍要处理 `null` |

### 5.3 配置与端点

| 配置/端点 | 值 | 说明 |
|---|---|---|
| `spring.ai.mcp.server.enabled` | `true` | 启用 Server 自动配置 |
| `spring.ai.mcp.server.type` | `SYNC` / `ASYNC` | 工具执行模型；本工程同步 |
| `spring.ai.mcp.server.protocol` | `STREAMABLE` / `SSE` / `STDIO` | 传输协议；Web 工程用 Streamable HTTP |
| `...annotation-scanner.enabled` | `true` | 扫描 `@McpTool`；关闭后工具列表为空 |
| `...instructions` | 文本 | 服务端能力说明，返回给客户端 |
| `POST /mcp` | JSON-RPC | initialize、tools/list、tools/call 的统一入口 |
| `GET /mcp/health` | JSON | 本工程自定义存活探针，不属于 MCP 协议 |

### 5.4 工具类

| 类 | 工具名 | 参数 | 返回 |
|---|---|---|---|
| `WeatherMcpTools` | `getWeatherForecast` | `city`（城市名） | 模拟天气字符串，`generateOutputSchema=true` |
| `OrderMcpTools` | `queryOrder` | `orderNo`（订单号） | 固定 JSON 字符串：订单号、状态、金额、币种、商品 |

工具类只加 `@Component` 和 `@McpTool`，不需要在配置类手动注册；`annotation-scanner` 会读取 Bean 上的注解并生成 `McpSchema.Tool`。

### 5.5 协议交互顺序

```text
Client                          Server
  | -- initialize --------------> |
  | <-- serverInfo/capabilities - |
  | -- tools/list --------------> |
  | <-- [getWeatherForecast,...]  |
  | -- tools/call --------------> |
  | <-- CallToolResult ---------- |
```

`STREAMABLE` 用单个 `/mcp` 端点承载上述 JSON-RPC；`SSE` 需要长连接事件端点 + POST 端点，已自 2.0 起废弃；`STDIO` 适合本地进程，不适用于本 Web 工程。

## 6. 过程问题与解决

| 现象 | 原因 | 解决 |
|---|---|---|
| 注解包名易写错（旧教程用 `org.springframework.ai.tool.annotation`） | Spring AI 2.1 的 MCP 注解包已调整为 `org.springframework.ai.mcp.annotation` | 直接复用已验证参考项目的 `McpTool` / `McpToolParam` 包路径 |
| Boot 4 中 Web starter 名称变化 | Boot 3 的 `spring-boot-starter-web` 在 Boot 4 中改为 `spring-boot-starter-webmvc` | 保留 webmvc starter，并在 MCP starter 中排除旧 web starter |
| 协议配置写法不统一 | 参考项目用小写 `streamable`，课程要求大写 `STREAMABLE` | 两种写法均可解析；本工程按课程要求使用大写，编译通过 |

## 7. 避坑实践

- MCP 工具端点是 `POST /mcp`，直接浏览器 GET 不会得到工具列表；必须通过 MCP 客户端完成 initialize 握手。
- HTTP 端点默认无认证，仅供本机演示；生产环境必须加鉴权与网络隔离，不要把 8088 暴露到公网。
- `STREAMABLE` 与 `SSE` 不可混用；客户端和服务端协议必须一致，否则 tools/list 失败。
- `generateOutputSchema=true` 便于客户端理解返回结构，但工具方法返回类型应尽量简单稳定；本工程统一返回字符串。
