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

## 5. api.http 使用

- `@baseUrl = http://localhost:8088`。
- `GET {{baseUrl}}/mcp/health`：启动后可直接执行，返回 `{"status":"UP","server":"mcp-server"}`。
- `POST /mcp` 是 MCP 协议端点，由 MCP 客户端按 JSON-RPC 调用，不适合手工发普通 JSON 请求。可用 `npx @modelcontextprotocol/inspector` 验证：选择 Streamable HTTP，Transport URL 填 `http://localhost:8088/mcp`，连接后应看到 `getWeatherForecast` 与 `queryOrder` 两个工具并可发起调用。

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

## 8. 验收记录

- 编译命令：`export JAVA_HOME=/Users/liurenkui/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home; cd <工程目录> && ./mvnw -q clean compile`。
- 结果：通过，退出码 0，无警告/错误输出。
- 未启动应用（按要求只做编译验证）；运行时 MCP Inspector 连接与工具调用待联调阶段验证。
- 文件清单：`pom.xml`、`src/main/java/com/lrk/McpServerApplication.java`、`src/main/java/com/lrk/tools/WeatherMcpTools.java`、`src/main/java/com/lrk/tools/OrderMcpTools.java`、`src/main/java/com/lrk/controller/HealthController.java`、`src/main/resources/application.yaml`、`api.http`、本文档。
