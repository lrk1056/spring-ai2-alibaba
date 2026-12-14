# 课程1：基础聊天、流式输出与 Advisor 学习笔记

## 1. 课程目标与知识点

- 同步聊天：`ChatClient.prompt().user(...).call().content()`。
- 流式聊天：`stream().content()` 返回 `Flux<String>`，Controller 用 `produces = "text/event-stream;charset=UTF-8"` 以 SSE 形式推送。
- 完整响应：`stream().chatResponse()` 拿到带元数据的事件，可读取模型名、token 用量；本工程取每次片段文本演示。
- 内置日志 Advisor：`SimpleLoggerAdvisor`，DEBUG 级别打印完整请求/响应。
- 自定义 Advisor：同时实现 `CallAdvisor` 与 `StreamAdvisor`，用 `getOrder()` 控制链上顺序（值越小越先进入，呈栈式）。

## 2. 依赖与版本

| 依赖 | 作用 |
|---|---|
| `spring-boot-starter-webmvc` 4.2.0 | Web MVC（Boot 4 中 web starter 名为 webmvc） |
| `com.alibaba.cloud.ai:spring-ai-alibaba-starter-dashscope` 2.1.0.1 | Alibaba 原生 DashScope starter，自动装配 `DashScopeChatModel` |
| `spring-ai-bom` 2.1.0 / `spring-ai-alibaba-bom` 2.1.0.1 / `spring-ai-alibaba-extensions-bom` 2.1.0.1 | 统一版本管理，依赖不写 version |

三个 BOM 必须同时 import，顺序上把 `spring-ai-bom` 放前面，确保 Spring AI 核心版本为 2.1.0。

## 3. 配置逐项讲解

```yaml
spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}   # 只从环境变量读，禁止硬编码
      chat:
        model: qwen-plus                 # 默认即 qwen-plus，显式声明便于对照
```

- 配置前缀来自源码：`DashScopeConnectionProperties.CONFIG_PREFIX = "spring.ai.dashscope"`（api-key、base-url、read-timeout）。
- `spring.ai.dashscope.chat` 对应 `DashScopeChatProperties`，默认模型常量 `DEFAULT_CHAT_MODEL = ChatModel.QWEN_PLUS`。
- `spring.ai.model.chat=dashscope` 是自动配置的启用条件，`matchIfMissing=true`，所以不配也会启用；base-url 已内置默认值，无需配置。
- 对照：OpenAI 兼容模式用 `spring.ai.openai.base-url=https://dashscope.aliyuncs.com/compatible-mode/v1` + `spring-ai-starter-model-openai`，本工程未采用，仅作知识对比。

## 4. 核心代码讲解

- `config/AiConfiguration.java`：声明两个 ChatClient Bean。`chatClient` 挂 `SimpleLoggerAdvisor`；`customAdvisorChatClient` 挂 `MyTimingAdvisor` + `SimpleLoggerAdvisor`。业务类按名称注入。
- `advisor/MyTimingAdvisor.java`：`adviseCall` 在 `chain.nextCall(request)` 前后打点计时；`adviseStream` 用 `doOnComplete` 统计流式总耗时。`getName()` 唯一标识，`getOrder()` 取 `LOWEST_PRECEDENCE - 100` 让其排在内置 Advisor 之后。
- `controller/ChatController.java`：4 个接口对应 4 种用法，均通过注解声明，无硬编码路由。

## 5. api.http 使用

先设置环境变量 `AI_DASHSCOPE_API_KEY`，启动应用（`./mvnw spring-boot:run`）后在 IDE HTTP Client 中执行。变量 `question` 用 `--get --data-urlencode` 或 IDE 自动编码；中文参数直接拼在 URL 里会因未编码返回 400，这是实测踩到的坑。

## 6. 过程问题与解决

| 现象 | 原因 | 解决 |
|---|---|---|
| 中文 question 返回 HTTP 400 | URL 中中文未做百分号编码 | 用 curl `--get --data-urlencode`，或 IDE HTTP Client 自动编码 |
| 流式接口无分片 | produces 未设为 SSE | 设 `produces = "text/event-stream;charset=UTF-8"` |
| 多个 ChatClient 注入冲突 | `@Resource` 按类型注入时存在多个 Bean | 用 `@Resource(name = "...")` 按名称注入 |

## 7. 避坑实践

- 官方文档 Advisors 页混有旧 API 名（`CallAroundAdvisor` / `nextAroundCall`，1.0 M3 时代），2.1 主线以 `CallAdvisor` / `StreamAdvisor` / `nextCall` / `nextStream` 为准。
- `ChatModel.stream()` 分片可能只含元数据或空文本，演示流式输出优先用 `ChatClient.stream()`。
- `getOrder()` 值越小越先进入请求阶段，响应阶段顺序相反——日志顺序看起来是"反的"属于正常。

## 8. 验收记录

- `./mvnw clean compile`：通过（JDK 21，显式 `JAVA_HOME` 指向 openjdk-21.0.2）。
- `./mvnw spring-boot:run`：Tomcat 启动于 8081，`Started ChatApplication in 0.932 seconds`。
- `GET /chat/sync`：实测返回 `Hi there!...`（真实调用通义千问成功）。
- `GET /chat/stream?question=用中文说你好`：返回 `data: 你好` SSE 分片。
- `GET /chat/advisor`：返回正常，控制台可见 `[MyTimingAdvisor] 同步请求进入/响应返回，耗时=1141ms` 日志。
