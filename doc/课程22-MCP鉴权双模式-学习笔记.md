# 课程22 · MCP 鉴权双模式（自定义 Header / API Key / OAuth2）

## 1. 本课目标

把原 `spring-ai-alibaba-mcp-auth-example` 中的两组鉴权示例整合成一套可从前端交互的工程：

- 原第一组：`mcp-auth-web-server` + `mcp-auth-client`，通过 `token-1` 自定义 Header 鉴权。
- 原第二组：`mcp-security-webmvc-server` + `mcp-oauth2-authorization-server` + `mcp-security-client`，通过 OAuth2 Client Credentials（以及 API Key）鉴权。

整合后：

| 模块 | 端口 | 职责 |
|---|---|---|
| `spring-ai-alibaba-mcp-example-auth-server` | 8105 | 一个 `/mcp` 端点，统一支持三种鉴权；同时内嵌 OAuth2 授权服务器 |
| `spring-ai-alibaba-mcp-example-auth-client` | 8104 | Web REST 客户端，按模式建立 MCP 连接并调用 DashScope 大模型 |
| `spring-ai2-alibaba-frontend` `/class22` | 5173 | 前端选择鉴权模式、查看工具、发起对话 |

## 2. Server 端设计

### 2.1 工具与鉴权过滤器

- `TimeService#getCityTimeMethod`：查询指定时区当前时间，从 `UserInfoHolder` 读取登录用户。
- `SecureCityWeatherService#getSecureWeather`：查询受保护的城市天气。
- `McpAuthFilter`：`OncePerRequestFilter`，在 `BearerTokenAuthenticationFilter` 之前执行：
  - 请求头 `token-1: yingzi-1` → 认证为 `custom-header-user`，并写入 `UserInfoHolder = Fake_UserInfo`；
  - 请求头 `X-API-Key: mycustomapikey` → 认证为 `api-key-user`；
  - 都没有时放行，由 Spring Security 资源服务器继续校验 `Authorization: Bearer`。

### 2.2 两条 SecurityFilterChain

1. `@Order(1)` 授权服务器过滤链：匹配 `OAuth2AuthorizationServerConfigurer#getEndpointsMatcher()`，处理 `/oauth2/token`、`/.well-known/oauth-authorization-server` 等端点。
2. `@Order(2)` MCP Server 过滤链：除 `/health` 外全部要求认证；开启 `oauth2ResourceServer().jwt()`，并挂载 `McpAuthFilter`。

### 2.3 内嵌授权服务器

- 注册客户端：`clientId=mcp-client`、`clientSecret=secret`（DelegatingPasswordEncoder 加密存储）、`grant_type=client_credentials`、`scope=mcp.read`。
- 启动时生成 RSA 2048 密钥对作为 JWKSource；资源服务器直接用公钥构造 `NimbusJwtDecoder` 验签，避免启动时请求自身 `issuer-uri`。
- 申请令牌示例：

```bash
curl -u mcp-client:secret \
  -X POST http://localhost:8105/oauth2/token \
  -d 'grant_type=client_credentials&scope=mcp.read'
```

## 3. Client 端设计

### 3.1 按模式创建 MCP 客户端

`AuthMcpChatService` 按 `mode` 懒加载并缓存 `McpSyncClient`（`ConcurrentHashMap`）：

| mode | 请求头 |
|---|---|
| `header` | `token-1: yingzi-1` |
| `apikey` | `X-API-Key: mycustomapikey` |
| `oauth2` | `Authorization: Bearer <token>`（`client_credentials` 获取并缓存） |

底层使用 `HttpClientStreamableHttpTransport.builder(serverUrl).endpoint("/mcp")` 与 `McpClient.sync(transport)`，通过 `McpSyncHttpClientRequestCustomizer` 的函数式接口在每次请求前添加对应请求头。

### 3.2 REST 接口

- `GET /auth/modes`：返回三种模式说明。
- `GET /auth/tools?mode=header|apikey|oauth2`：返回当前模式下 MCP Server 暴露的工具清单。
- `POST /auth/chat`：请求体 `{ "mode": "oauth2", "question": "北京现在几点？" }`，后端把 MCP 工具回调交给 `ChatClient`，由 DashScope 模型自动选择工具并回答。

> 运行 `/auth/chat` 需要设置环境变量 `AI_DASHSCOPE_API_KEY`；`/auth/tools` 不需要模型 Key。

## 4. 配置说明

Server `application.yaml`：

```yaml
server:
  port: 8105
spring:
  ai:
    mcp:
      server:
        enabled: true
        name: auth-mcp-server
        protocol: STREAMABLE
        streamable-http:
          mcp-endpoint: /mcp
auth:
  server:
    issuer: http://localhost:8105
```

Client `application.yaml` 中 `auth.mcp.server-url / authority / client-id / client-secret` 与 Server 保持一致即可；`spring.ai.dashscope.api-key` 取自 `AI_DASHSCOPE_API_KEY`。

## 5. 踩坑记录

### 5.1 Spring Boot 4 打包后报 `NoClassDefFoundError: org/apache/commons/logging/LogFactory`

- 现象：Server 启动即失败，fat jar 中缺少 `commons-logging`。
- 根因：`spring-ai-starter-mcp-server-webmvc` 排除了旧的 `spring-boot-starter-web`，而 Boot 4 的 `spring-boot-starter-webmvc` 未传递 `commons-logging`。
- 修复：Server `pom.xml` 显式加入 `commons-logging:commons-logging:1.4.0`（注意 groupId 是 `commons-logging`，不是 `org.apache.commons`）。
- 验证：重新打包后 `java -jar` 正常启动，`/health` 返回 200。

### 5.2 Spring Security 7.2 授权服务器类包路径变化

- 现象：编译报 `OAuth2AuthorizationServerConfigurer` 包不存在、`authorizationServer()` 方法不存在。
- 根因：Spring Security 7.2 将配置器迁到 `org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer`，且改为直接 `new OAuth2AuthorizationServerConfigurer()`。
- 修复：更新 import 并使用无参构造；`getEndpointsMatcher()` 仍可用。
- 验证：编译通过，`/oauth2/token` 可正常签发令牌。

### 5.3 Spring AI 2.1 使用 Jackson 3

- 现象：Client 引用 `com.fasterxml.jackson.databind.ObjectMapper` 编译失败。
- 根因：新版本已切换 `tools.jackson`，不再是 Jackson 2 包名。
- 修复：令牌响应解析改用项目已有的 fastjson2 `JSONObject`，减少依赖。

## 6. 验证结果

```text
POST /mcp 无任何鉴权头                     -> 401
POST /mcp + token-1: yingzi-1              -> 200（initialize 成功）
POST /mcp + X-API-Key: mycustomapikey      -> 200（initialize 成功）
POST /oauth2/token (client_credentials)    -> 200 返回 access_token
POST /mcp + Authorization: Bearer <token>  -> 200（initialize 成功）
GET  /auth/tools?mode=header|apikey|oauth2 -> 返回 getCityTimeMethod、getSecureWeather
```
