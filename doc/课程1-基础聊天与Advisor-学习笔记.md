# 课程1：基础聊天、流式输出与 Advisor 学习笔记

## 1. 课程目标与知识点

- 同步聊天：`ChatClient.prompt().user(...).call().content()`。
- 流式聊天：`stream().content()` 返回 `Flux<String>`，Controller 用 `produces = "text/event-stream;charset=UTF-8"` 以 SSE 形式推送。
- 完整响应：`stream().chatResponse()` 拿到带元数据的事件，可读取模型名、token 用量；本工程取每次片段文本演示。
- 内置日志 Advisor：`SimpleLoggerAdvisor`，DEBUG 级别打印完整请求/响应。
- 自定义 Advisor：同时实现 `CallAdvisor` 与 `StreamAdvisor`，用 `getOrder()` 控制链上顺序（值越小越先进入，呈栈式）。
- 请求/响应可视化：`TraceCaptureAdvisor` 把 `ChatClientRequest` 与 `ChatResponse` 抓成 `ChatTrace`，以 JSON 返回前端，页面可展开对照真实报文。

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
- `controller/ChatController.java`：7 个接口覆盖 4 种基础用法、1 种原始 `ChatResponse` 流与 2 个请求/响应快照用法，均通过注解声明，无硬编码路由。
- `advisor/TraceCaptureAdvisor.java`：order 取 `LOWEST_PRECEDENCE - 1`，位于其他 Advisor 之后、终端 `ChatModelCallAdvisor` 之前（终端固定占用 `LOWEST_PRECEDENCE`，同值会被排到终端之后而不执行，实测踩到）。`adviseCall` / `adviseStream` 分别抓取最终 `Prompt`（model、temperature、messages）与 `ChatResponse`（文本、finishReason、usage、耗时、分片数），`snapshot()` 组装为 `trace/ChatTrace`。
- `/chat/trace` 与 `/chat/trace/stream`：前者直接返回 `ChatTrace`（含完整回答），后者用 `SseEmitter` 先发 `event: chunk` 分片，结束时补 `event: trace` 完整报文，前端据此展示与本次回答严格对应的 JSON。JSON 面板中的请求、响应各自支持折叠/展开，并提供“复制”按钮复制格式化后的完整 JSON。

前端课程 1 页面提供 7 个接口切换按钮，与控制器映射一一对应：

| 页面按钮 | 后端接口 | 返回形式 |
|---|---|---|
| 同步 | `/chat/sync` | 纯文本 |
| 流式 | `/chat/stream` | SSE `data:` 分片 |
| 流式响应 | `/chat/stream-response` | SSE `data:` 分片（来自 `chatResponse()`） |
| 原始 ChatResponse | `/chat/stream-chat-response` | SSE `data:`，每个 data 是完整 `ChatResponse` JSON |
| Advisor | `/chat/advisor` | 纯文本，控制台输出 Advisor 日志 |
| 同步 Trace | `/chat/trace` | `ChatTrace` JSON |
| 流式 Trace | `/chat/trace/stream` | `event: chunk` + `event: trace` |

`/chat/stream-chat-response` 直接把 `stream().chatResponse()` 的 `Flux<ChatResponse>` 交给 Spring MVC 序列化。前端按 `result.output.text` 增量显示，并把所有分片收进 `chunks` 供展开查看。注意：`ChatResponse` 只描述响应，不包含原始 `Prompt`，所以请求侧只能由前端按实际发送的 `question`、`stream` 还原；需要后端精确请求快照时仍用 `/chat/trace`。

## 5. 核心概念与常用类

### 5.1 一次调用经过哪些对象

`ChatClient` 是门面，`ChatModel` 是真正执行模型调用的组件，Advisor 是包在两者之间的拦截链。一次请求的对象流转如下：

```text
ChatClient.prompt()
   │
   ▼
ChatClient.ChatClientRequestSpec      链式 DSL，尚未发请求
   │  .system/.user/.messages/.options/.advisors/.tools/.call/.stream
   ▼
ChatClientRequest                     真正进入 Advisor 链的请求
   ├─ Prompt
   │   ├─ instructions: List<Message>  system / user / assistant / tool 消息
   │   └─ options: ChatOptions         model / temperature / maxTokens ...
   └─ context: Map<String,Object>      Advisor、工具等共享的上下文
   │
   ▼
CallAdvisor / StreamAdvisor 链
   │
   ▼
ChatModel.call() / ChatModel.stream()
   │
   ▼
ChatResponse                          模型层响应：Generation + metadata
   │
   ▼
ChatClientResponse                    ChatClient 层包装：chatResponse + context
   │
   ▼
CallResponseSpec / StreamResponseSpec  content() / chatResponse() / entity()
```

### 5.2 常用类速查

| 类 / 接口 | 形态与位置 | 关键成员 | 学习要点 |
|---|---|---|---|
| `ChatClient` | 门面接口，位于 `org.springframework.ai.chat.client`。 | <ul><li><code>prompt()</code>：开启一次请求，返回链式请求规格。</li><li><code>builder()</code>：获取 <code>ChatClient.Builder</code>，用于创建并定制 <code>ChatClient</code>。</li><li><code>defaultAdvisors()</code>：<code>ChatClient.Builder</code> 的方法，用于配置默认 Advisor 链。</li><li><code>defaultOptions()</code>：<code>ChatClient.Builder</code> 的方法，用于配置默认模型参数。</li></ul> | 业务代码通常只依赖它，不直接操作 `ChatModel`。 |
| `ChatModel` | 模型执行接口。 | <ul><li><code>call(Prompt)</code>：同步执行模型调用，输入 <code>Prompt</code>，返回 <code>ChatResponse</code>。</li><li><code>stream(Prompt)</code>：流式执行模型调用，返回 <code>Flux&lt;ChatResponse&gt;</code>。</li></ul> | `ChatClient` 最终委托它；本项目的具体实现是 `DashScopeChatModel`。 |
| `CallAdvisor` / `StreamAdvisor` | Advisor 拦截链接口。 | <ul><li><code>adviseCall()</code>：同步 Advisor 入口，接收 <code>ChatClientRequest</code>，返回 <code>ChatClientResponse</code>。</li><li><code>adviseStream()</code>：流式 Advisor 入口，处理 <code>Flux&lt;ChatClientResponse&gt;</code>。</li><li><code>getOrder()</code>：返回排序值，决定 Advisor 在链中的执行顺序。</li></ul> | 在模型调用前后织入逻辑；`TraceCaptureAdvisor` 同时实现两者。 |
| `Message` 家族 | 消息模型。 | <ul><li><code>getMessageType()</code>：返回消息类型，如 <code>SYSTEM</code>、<code>USER</code>、<code>ASSISTANT</code>、<code>TOOL</code>。</li><li><code>getText()</code>：返回消息的文本内容。</li></ul> | `SystemMessage`、`UserMessage`、`AssistantMessage`、`ToolResponseMessage` 等都实现 `Message`。 |
| `ChatClient.ChatClientRequestSpec` | `ChatClient` 的嵌套接口。 | <ul><li><code>system()</code>：追加 system 消息，支持字符串、<code>Resource</code> 或 <code>Consumer</code>。</li><li><code>user()</code>：追加 user 消息，支持字符串、<code>Resource</code> 或 <code>Consumer</code>。</li><li><code>messages()</code>：追加一组完整 <code>Message</code>，适合传入多轮历史。</li><li><code>options()</code>：设置本次请求的 <code>ChatOptions.Builder</code>。</li><li><code>advisors()</code>：为本次请求挂载 Advisor。</li><li><code>tools()</code>：注册工具对象，供模型调用。</li><li><code>call()</code>：执行同步请求，返回 <code>CallResponseSpec</code>。</li><li><code>stream()</code>：执行流式请求，返回 <code>StreamResponseSpec</code>。</li></ul> | 链式请求规格；调用 `call()` / `stream()` 前不会发请求。注意 FQCN 是 `ChatClient.ChatClientRequestSpec`，不是顶层 `ChatClientRequestSpec`。 |
| `ChatClientRequest` | `record(Prompt prompt, Map<String,Object> context)`。 | <ul><li><code>prompt()</code>：获取本次请求的 <code>Prompt</code>（消息 + <code>ChatOptions</code>）。</li><li><code>context()</code>：获取 Advisor、工具等共享的上下文 <code>Map</code>。</li><li><code>mutate()</code>：基于当前请求创建 Builder，修改后生成新的请求对象。</li><li><code>builder()</code>：静态方法，创建空的请求 Builder。</li></ul> | Advisor 真正拿到的请求对象；`context` 是可传递的共享 Map。 |
| `Prompt` | 请求内容载体。 | <ul><li><code>getInstructions()</code>：返回完整的消息列表，包含 system、user、assistant、tool 消息。</li><li><code>getOptions()</code>：返回本请求的 <code>ChatOptions</code>，可能为空。</li><li><code>getContents()</code>：把所有消息文本拼接成一个字符串视图。</li><li><code>getSystemMessage()</code>：获取 system 消息。</li><li><code>getUserMessage()</code>：获取 user 消息。</li></ul> | `instructions` 才是完整消息列表；`getContents()` 只是文本拼接视图。 |
| `ChatOptions` | 模型参数接口。 | <ul><li><code>getModel()</code>：返回模型名，如 <code>qwen-plus</code>。</li><li><code>getTemperature()</code>：返回采样温度。</li><li><code>getMaxTokens()</code>：返回最大生成 token 数。</li><li><code>getTopP()</code>：返回核采样概率阈值。</li><li><code>getTopK()</code>：返回每步候选 token 数。</li><li><code>getStopSequences()</code>：返回停止生成的字符串序列。</li></ul> | 未设置的字段返回 `null`；用 `ChatOptions.builder()` 构造。 |
| `ChatResponse` | 模型层响应。 | <ul><li><code>getResults()</code>：返回全部候选 <code>Generation</code>。</li><li><code>getResult()</code>：返回第一个候选 <code>Generation</code>。</li><li><code>getMetadata()</code>：返回响应元数据 <code>ChatResponseMetadata</code>。</li><li><code>hasToolCalls()</code>：判断响应中是否包含工具调用。</li></ul> | `getResult()` 是第一个候选；`getResults()` 是全部候选；不包含原始请求。 |
| `Generation` | 单个候选结果。 | <ul><li><code>getOutput()</code>：返回 <code>AssistantMessage</code> 形式的模型输出。</li><li><code>getMetadata()</code>：返回 <code>ChatGenerationMetadata</code> 形式的生成元数据。</li></ul> | `output` 是 `AssistantMessage`，`metadata` 是 `ChatGenerationMetadata`。 |
| `AssistantMessage` | 助手消息。 | <ul><li><code>getText()</code>：返回助手文本。</li><li><code>getToolCalls()</code>：返回模型发起的工具调用列表。</li><li><code>getMedia()</code>：返回图片、音频等媒体内容。</li><li><code>getReasoning()</code>：返回推理内容（模型支持时才有）。</li><li><code>getMetadata()</code>：返回消息级元数据。</li></ul> | 流式分片里的文本通常是增量，不是累计值。 |
| `ChatClientResponse` | `record(ChatResponse chatResponse, Map<String,Object> context)`。 | <ul><li><code>chatResponse()</code>：返回模型层 <code>ChatResponse</code>。</li><li><code>context()</code>：返回 Advisor 链传递的上下文 <code>Map</code>。</li><li><code>mutate()</code>：基于当前响应创建 Builder，修改后生成新的响应对象。</li></ul> | Advisor 链的通用返回载体；`ChatResponse` 只是它内部的一项。 |
| `ChatResponseMetadata` | 响应元数据。 | <ul><li><code>getId()</code>：返回响应 ID。</li><li><code>getModel()</code>：返回实际模型名。</li><li><code>getUsage()</code>：返回 token 用量 <code>Usage</code>。</li><li><code>getRateLimit()</code>：返回请求/Token 限额信息。</li><li><code>getPromptMetadata()</code>：返回每个 prompt 的内容过滤元数据。</li></ul> | `usage`、`model` 在部分分片或异常响应中可能为空。 |
| `ChatGenerationMetadata` | 单个候选的元数据。 | <ul><li><code>getFinishReason()</code>：返回结束原因，如 <code>STOP</code>。</li><li><code>getFinishReasonCategory()</code>：返回归一化的结束分类，如 <code>COMPLETED</code>。</li><li><code>getContentFilters()</code>：返回内容过滤信息。</li></ul> | `finishReason` 常见值有 `STOP`、`LENGTH`、`TOOL_CALLS` 等，具体以适配器为准。 |
| `Usage` | token 用量。 | <ul><li><code>getPromptTokens()</code>：返回提示词 token 数。</li><li><code>getCompletionTokens()</code>：返回生成 token 数。</li><li><code>getTotalTokens()</code>：返回总 token 数。</li><li><code>getNativeUsage()</code>：返回模型厂商原始的 usage 对象。</li></ul> | 流式响应往往在最后一个分片才带 usage，不能假定每片都有。 |
| `ChatClient.CallResponseSpec` | 同步响应规格。 | <ul><li><code>content()</code>：返回纯文本回答。</li><li><code>chatResponse()</code>：返回完整 <code>ChatResponse</code>。</li><li><code>chatClientResponse()</code>：返回带上下文的 <code>ChatClientResponse</code>。</li><li><code>entity()</code>：把回答直接转换为结构化对象。</li><li><code>responseEntity()</code>：同时返回 <code>ChatResponse</code> 和结构化对象。</li></ul> | `content()` 取纯文本；`chatResponse()` 取完整模型响应；`entity()` 直接转结构化对象。 |
| `ChatClient.StreamResponseSpec` | 流式响应规格。 | <ul><li><code>content()</code>：返回 <code>Flux&lt;String&gt;</code> 文本流。</li><li><code>chatResponse()</code>：返回 <code>Flux&lt;ChatResponse&gt;</code> 响应流。</li><li><code>chatClientResponse()</code>：返回 <code>Flux&lt;ChatClientResponse&gt;</code> 响应流。</li></ul> | 分别返回 `Flux<String>`、`Flux<ChatResponse>`、`Flux<ChatClientResponse>`。 |

### 5.3 `ChatClientRequestSpec` 常用方法

| 方法 | 作用 |
|---|---|
| `system(String)` / `system(Resource)` | 追加 system 消息；可传文本或资源文件 |
| `user(String)` / `user(Resource)` | 追加 user 消息 |
| `messages(Message...)` / `messages(List<Message>)` | 直接追加完整消息对象，适合多轮历史 |
| `options(ChatOptions.Builder<?>)` | 设置本次请求的模型参数；注意参数是 Builder，不是已经 `build()` 的 `ChatOptions` |
| `advisors(Advisor...)` / `advisors(List<Advisor>)` | 本次请求额外挂载 Advisor |
| `tools(Object...)` / `toolCallbacks(...)` | 注册工具或工具回调 |
| `toolContext(Map<String,Object>)` | 给工具传递上下文 |
| `call()` | 终止链式调用，执行同步请求，返回 `CallResponseSpec` |
| `stream()` | 终止链式调用，执行流式请求，返回 `StreamResponseSpec` |

常用调用形态：

```java
// 同步：只要文本
String text = chatClient.prompt()
        .system("你是一个简洁的助手")
        .user(question)
        .call()
        .content();

// 同步：要完整 ChatResponse（含 finishReason、usage）
ChatResponse response = chatClient.prompt()
        .user(question)
        .call()
        .chatResponse();

// 流式：每个分片都是 ChatResponse，可直接交给 Spring MVC 输出 SSE
Flux<ChatResponse> flux = chatClient.prompt()
        .user(question)
        .stream()
        .chatResponse();

// 需要 Advisor 链的上下文时，取 ChatClientResponse 包装
ChatClientResponse clientResponse = chatClient.prompt()
        .user(question)
        .call()
        .chatClientResponse();
```

`ChatOptions` 的常用参数：

| 参数 | 类型 | 含义 |
|---|---|---|
| `model` | `String` | 模型名，如 `qwen-plus`；不设时由模型/自动配置决定 |
| `temperature` | `Double` | 采样温度，越高越发散 |
| `maxTokens` | `Integer` | 最大生成 token 数 |
| `topP` | `Double` | 核采样概率阈值 |
| `topK` | `Integer` | 每步候选 token 数 |
| `frequencyPenalty` | `Double` | 按词频惩罚重复 token |
| `presencePenalty` | `Double` | 按是否出现过惩罚 token |
| `stopSequences` | `List<String>` | 遇到任一序列停止生成 |

```java
ChatOptions.Builder<?> options = ChatOptions.builder()
        .model("qwen-plus")
        .temperature(0.7)
        .maxTokens(1024);

String answer = chatClient.prompt()
        .user(question)
        .options(options)
        .call()
        .content();
```

### 5.4 Advisor 中的请求与响应

Advisor 拿到的不是 `String`，而是带完整上下文的对象：

```java
@Override
public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
    Prompt prompt = request.prompt();                 // 消息 + ChatOptions
    Map<String, Object> context = request.context();  // Advisor / 工具共享数据
    ChatClientResponse response = chain.nextCall(request);
    ChatResponse raw = response.chatResponse();       // 模型原始响应
    return response;
}
```

- `request.context()` 与 `response.context()` 沿同一条 Advisor 链传递，通常包含请求上下文，可在链上补充；不要假设框架内部 key 的固定名称。
- `ChatClientResponse` 是 Advisor 链的返回值；`ChatResponse` 是模型层的响应。两者不要混用。
- `TraceCaptureAdvisor` 在 `adviseCall` / `adviseStream` 中读 `request.prompt()` 和 `response.chatResponse()`，再组装成项目自定义的 `ChatTrace`。

## 6. JSON 结构与参数说明

课程 1 有三类 JSON 容易混淆：

1. 项目自定义的 `ChatTrace`：给页面看的精简请求/响应快照；
2. Spring AI 原始的 `ChatResponse`：`/chat/stream-chat-response` 的每个 SSE `data:`；
3. `ChatClientRequest` / `ChatClientResponse`：Advisor 链内部对象，通常不直接作为接口返回。

### 6.1 `ChatTrace`：页面使用的精简结构

`GET /chat/trace` 返回一个 `ChatTrace`；`GET /chat/trace/stream` 最后一条 `event: trace` 的 `data` 也是同一结构。示例（数值仅示意）：

```json
{
  "request": {
    "model": "qwen-plus",
    "temperature": null,
    "maxTokens": null,
    "stream": false,
    "messages": [
      { "role": "user", "content": "用一句话介绍 Spring AI Alibaba" }
    ]
  },
  "response": {
    "content": "Spring AI Alibaba 是面向阿里云通义模型的 Spring AI 集成。",
    "model": "qwen-plus",
    "finishReason": "STOP",
    "usage": {
      "promptTokens": 21,
      "completionTokens": 38,
      "totalTokens": 59
    },
    "elapsedMs": 1432,
    "chunks": 1
  }
}
```

`request` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `model` | `string \| null` | 来自 `Prompt.options.model`；未显式设置时为 `null` |
| `temperature` | `number \| null` | 来自 `Prompt.options.temperature` |
| `maxTokens` | `number \| null` | 来自 `Prompt.options.maxTokens` |
| `stream` | `boolean` | 同步为 `false`，流式为 `true`；由 `adviseCall` / `adviseStream` 决定 |
| `messages` | `array` | 完整消息列表；每项只有 `role`、`content` 两个字段 |
| `messages[].role` | `string` | `system`、`user`、`assistant`、`tool` |
| `messages[].content` | `string` | 文本内容；图片、工具调用等非文本内容未纳入这个精简结构 |

`response` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `content` | `string` | 同步为完整回答；流式为所有文本分片拼接结果 |
| `model` | `string \| null` | 优先取请求 model，缺失时回退到 `ChatResponse.metadata.model` |
| `finishReason` | `string \| null` | 第一个 `Generation` 的结束原因，如 `STOP`、`LENGTH`、`TOOL_CALLS` |
| `usage` | `object \| null` | `promptTokens` / `completionTokens` / `totalTokens`；部分响应为空 |
| `elapsedMs` | `number` | 从请求开始到响应/流结束的耗时（毫秒） |
| `chunks` | `number` | 有文本的响应分片数；只有元数据、没有文本的分片不计数 |

### 6.2 原始 `ChatResponse`：模型层响应

`/chat/stream-chat-response` 的每个 SSE `data:` 是一个完整 `ChatResponse` JSON。示例（`results` 只展开一个候选，实际字段以 Jackson 输出为准）：

```json
{
  "metadata": {
    "id": "",
    "model": "qwen-plus",
    "usage": {
      "promptTokens": 21,
      "completionTokens": 38,
      "totalTokens": 59
    },
    "rateLimit": {
      "requestsLimit": 0,
      "requestsRemaining": 0,
      "requestsReset": "PT0S",
      "tokensLimit": 0,
      "tokensRemaining": 0,
      "tokensReset": "PT0S"
    },
    "promptMetadata": []
  },
  "result": {
    "metadata": {
      "finishReason": "STOP",
      "finishReasonCategory": "COMPLETED",
      "contentFilters": []
    },
    "output": {
      "messageType": "ASSISTANT",
      "text": "Spring AI Alibaba",
      "parts": [
        { "type": "text", "text": "Spring AI Alibaba", "payload": null, "attributes": {} }
      ],
      "toolCalls": [],
      "media": [],
      "reasoning": [],
      "metadata": { "messageType": "ASSISTANT" }
    }
  },
  "results": [
    { "metadata": { "finishReason": "STOP" }, "output": { "text": "Spring AI Alibaba" } }
  ]
}
```

顶层字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `metadata` | `object` | `ChatResponseMetadata`，整次响应的元数据 |
| `result` | `object \| null` | `getResult()`：第一个候选 `Generation`；没有候选时为 `null` |
| `results` | `array` | `getResults()`：全部候选 `Generation`，通常只有一个 |

`metadata` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | `string` | 响应 ID；适配器不提供时可能为空串 |
| `model` | `string` | 实际模型名 |
| `usage` | `object` | `promptTokens`、`completionTokens`、`totalTokens`，还可能包含缓存 token 等扩展字段 |
| `rateLimit` | `object` | 请求/Token 限额与剩余量；`*Reset` 是 ISO-8601 时长，如 `PT0S` |
| `promptMetadata` | `array` | 每个 prompt 的内容过滤元数据；普通响应通常为空数组 |

`Generation` / `output` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `metadata.finishReason` | `string \| null` | 结束原因 |
| `metadata.finishReasonCategory` | `string` | 归一化分类，如 `COMPLETED` |
| `metadata.contentFilters` | `array` | 内容过滤信息，通常为空 |
| `output.messageType` | `string` | 助手消息通常为 `ASSISTANT` |
| `output.text` | `string \| null` | 文本内容；流式时是**增量**，需要前端拼接 |
| `output.parts` | `array` | 多模态内容分片；每项含 `type`、`text`、`payload`、`attributes` |
| `output.toolCalls` | `array` | 工具调用；普通文本回答为空数组 |
| `output.media` | `array` | 图片/音频等媒体内容 |
| `output.reasoning` | `array` | 推理内容（模型支持时才有） |
| `output.metadata` | `object` | 消息级元数据，至少包含 `messageType` |

流式解析注意：

- 每个 `data:` 是**一个完整 `ChatResponse`**，不是 OpenAI 的 `choices[].delta` 结构；文本在 `result.output.text`。
- 分片可能只有元数据、`result` 为 `null` 或 `text` 为空，应跳过而不是当成结束。
- `usage` 和 `finishReason` 可能只在最后一个分片出现；不要要求每片都有。
- `result` 与 `results[0]` 内容通常重复；取其中一个即可，避免重复拼接。

### 6.3 `ChatClientRequest` / `ChatClientResponse` 的 JSON 形态

这两个是 Advisor 链内部对象。如果直接用 Jackson 序列化，顶层结构如下（`ChatClientRequest.prompt` 会额外输出派生 getter，示例只保留核心字段）：

```json
{
  "prompt": {
    "instructions": [
      {
        "messageType": "USER",
        "text": "你好",
        "media": [],
        "parts": [
          { "type": "text", "text": "你好", "payload": null, "attributes": {} }
        ],
        "metadata": { "messageType": "USER" }
      }
    ],
    "options": {
      "model": "qwen-plus",
      "temperature": 0.7,
      "maxTokens": 1024
    }
  },
  "context": { "traceId": "demo-1" }
}
```

`ChatClientResponse` 的核心字段：

```json
{
  "chatResponse": {
    "metadata": { "model": "qwen-plus" },
    "result": { "output": { "text": "你好！" } }
  },
  "context": { "traceId": "demo-1" }
}
```

`chatResponse` 的完整结构见 6.2，这里只保留定位字段。

字段说明：

| 对象 | 字段 | 说明 |
|---|---|---|
| `ChatClientRequest` | `prompt.instructions` | 完整消息列表，元素是 `Message` 子类 |
| `ChatClientRequest` | `prompt.options` | 本次请求的 `ChatOptions`；未设置时可能为 `null` |
| `ChatClientRequest` | `context` | Advisor / 工具共享的上下文 Map |
| `ChatClientResponse` | `chatResponse` | 原始 `ChatResponse`，结构见 6.2 |
| `ChatClientResponse` | `context` | 沿 Advisor 链传递的上下文 Map，通常包含请求上下文并可在链上补充 |

注意：直接序列化 `ChatClientRequest.prompt` 时，Jackson 会把 `Prompt` 的派生 getter 也输出，例如 `contents`、`userMessage`、`systemMessages` 等，字段会重复且体积较大。项目的 `ChatTrace.Request` 只抽取 `model`、`temperature`、`maxTokens`、`stream`、`messages`，就是为了得到稳定、可读的展示结构。

### 6.4 各接口的 SSE 帧对照

| 接口 | SSE 帧 | `data` 内容 |
|---|---|---|
| `/chat/sync` | 无 SSE，普通 HTTP 响应体 | 完整文本 |
| `/chat/stream` | `data: 文本分片` | 文本增量 |
| `/chat/stream-response` | `data: 文本分片` | 文本增量，来源是 `chatResponse()` 后抽取的文本 |
| `/chat/stream-chat-response` | `data: ChatResponse JSON` | 完整 `ChatResponse`，需 `JSON.parse` |
| `/chat/trace` | 无 SSE，普通 JSON | `ChatTrace` |
| `/chat/trace/stream` | `event: chunk` + `data: 文本分片`；最后 `event: trace` + `data: ChatTrace JSON` | 文本增量 + 汇总快照 |

前端 `streamSse` 按空行切分事件，累计 `data:` 行后交给 `onChunk` / `onEvent`；原始 `ChatResponse` 模式在 `onChunk` 中 `JSON.parse`，再从 `result.output.text` 取增量文本。

## 7. api.http 使用

先设置环境变量 `AI_DASHSCOPE_API_KEY`，启动应用（`./mvnw spring-boot:run`）后在 IDE HTTP Client 中执行。变量 `question` 用 `--get --data-urlencode` 或 IDE 自动编码；中文参数直接拼在 URL 里会因未编码返回 400，这是实测踩到的坑。

请求/响应快照接口：

```http
GET http://localhost:8081/chat/trace?question=用一句话介绍 Spring AI Alibaba
Accept: application/json
```

返回 `{request:{model,temperature,maxTokens,stream,messages[]},response:{content,model,finishReason,usage,elapsedMs,chunks}}`。

```http
GET http://localhost:8081/chat/trace/stream?question=用一句话介绍 Spring AI Alibaba
Accept: text/event-stream
```

SSE 输出形如 `event: chunk` + `data: 分片`，最后一条为 `event: trace` + `data: {完整 JSON}`。前端聊天页每条 AI 回答下方的「查看请求 / 响应 JSON」即调用这两个接口（同步用前者，流式用后者）；页面上方的接口切换还可单独调用 `/chat/sync`、`/chat/stream`、`/chat/stream-response`、`/chat/stream-chat-response`、`/chat/advisor`。

原始 `ChatResponse` 流：

```http
GET http://localhost:8081/chat/stream-chat-response?question=用一句话介绍 Spring AI Alibaba
Accept: text/event-stream
```

每个 `data:` 是一个完整 `ChatResponse` JSON，例如 `{"result":{"output":{"text":"你"}},"metadata":{"model":"qwen-plus","usage":{...}}}`；前端解析 `result.output.text` 渲染正文，并保留所有分片用于展示。

## 8. 过程问题与解决

| 现象 | 原因 | 解决 |
|---|---|---|
| 中文 question 返回 HTTP 400 | URL 中中文未做百分号编码 | 用 curl `--get --data-urlencode`，或 IDE HTTP Client 自动编码 |
| 流式接口无分片 | produces 未设为 SSE | 设 `produces = "text/event-stream;charset=UTF-8"` |
| 多个 ChatClient 注入冲突 | `@Resource` 按类型注入时存在多个 Bean | 用 `@Resource(name = "...")` 按名称注入 |

## 9. 避坑实践

- 官方文档 Advisors 页混有旧 API 名（`CallAroundAdvisor` / `nextAroundCall`，1.0 M3 时代），2.1 主线以 `CallAdvisor` / `StreamAdvisor` / `nextCall` / `nextStream` 为准。
- `ChatModel.stream()` 分片可能只含元数据或空文本，演示流式输出优先用 `ChatClient.stream()`。
- `getOrder()` 值越小越先进入请求阶段，响应阶段顺序相反——日志顺序看起来是"反的"属于正常。

## 10. 验收记录

- `./mvnw clean compile`：通过（JDK 21，显式 `JAVA_HOME` 指向 openjdk-21.0.2）。
- `./mvnw spring-boot:run`：Tomcat 启动于 8081，`Started ChatApplication in 0.932 seconds`。
- `GET /chat/sync`：实测返回 `Hi there!...`（真实调用通义千问成功）。
- `GET /chat/stream?question=用中文说你好`：返回 `data: 你好` SSE 分片。
- `GET /chat/advisor`：返回正常，控制台可见 `[MyTimingAdvisor] 同步请求进入/响应返回，耗时=1141ms` 日志。
