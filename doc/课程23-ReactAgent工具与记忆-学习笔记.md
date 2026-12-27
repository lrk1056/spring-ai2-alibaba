# 课程23 · ReactAgent 工具与记忆 — 学习笔记

## 目标
理解 ReAct（推理-行动）循环：模型自主决定是否调用工具、把工具结果回填给模型，直到给出最终答案。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-core`（端口 8106）
- 配置：`com.lrk.agent.core.react.ReactAgentConfig`
- 工具：`react.tools.FileReadTool`（`read_file`）、`react.tools.FileWriteTool`（`write_file`）
- 拦截器：`react.LogToolInterceptor`（继承 `ToolInterceptor`，打印工具名、参数、耗时、结果）
- 接口：`react.ReactController` → `POST /react/chat`、`POST /react/chat/stream`

## 核心要点
1. `ReactAgent.builder()` 依次设置 `name`、`description`、`instruction`（系统提示）、`model`、`tools`、`interceptors`、`saver`、`outputKey`、`enableLogging`。
2. 工具用 Spring AI 的 `@Tool` 注解声明，再由 `MethodToolCallbackProvider.builder().toolObjects(...).build().getToolCallbacks()` 转成 `ToolCallback[]`。
3. 记忆：`RunnableConfig.builder().threadId(threadId).build()` + `new MemorySaver()`，相同 threadId 的请求共享上下文。
4. 工具执行有沙箱限制：文件只能读写 `agent.workspace`（默认 `./agent-workspace`）目录内的文件，路径穿越会被拒绝。

## 接口示例
```json
POST /react/chat
{ "message": "把 Hello ReactAgent 写入 demo.txt，再读出来确认一下", "threadId": "react-demo-1" }
```

## 前端
`spring-ai2-alibaba-frontend` 页面 `/class23`（`ReactAgentView.vue`），通过代理 `/api/class23` → 8106 调用。

## 降级与配置
- 环境变量 `AI_DASHSCOPE_API_KEY` 未配置时，接口返回友好提示而不是堆栈。
