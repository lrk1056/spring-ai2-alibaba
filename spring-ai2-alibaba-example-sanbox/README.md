# 课程17 · 沙箱工具（Sandbox）

复刻自官方示例 `sandbox-simple-tool`，演示如何把 **Docker 沙箱**接入 Spring AI Alibaba 的 Agent 工具链，让模型不仅能调用本地函数，还能在隔离容器里跑 Python、Shell，甚至驱动浏览器。

## 课程定位

| 课程 | 主题 | 工具来源 |
| --- | --- | --- |
| 课程7 | 工具调用 | `@Tool` 本地方法（天气/时间/订单） |
| **课程17（本课）** | **沙箱工具** | **本地函数 + Docker 沙箱（Python/Shell/浏览器）** |

课程7 的工具运行在 JVM 进程内；本课的工具运行在独立 Docker 容器中，代码执行与宿主机隔离，这是 Agent 真正"动手干活"的基础设施。

## 核心概念

### 1. SandboxService —— 沙箱容器管理器

`io.agentscope.runtime.sandbox.manager.SandboxService` 基于 Docker 管理沙箱容器，支持预热容器池（`sandbox.pool.size`）。应用关闭时通过 `@PreDestroy` 统一清理。

### 2. BaseSandbox / BrowserSandbox —— 两类沙箱

| 沙箱 | 能力 | 对应工具 |
| --- | --- | --- |
| `BaseSandbox` | Python 单元格执行、Shell 命令 | `runPythonCode`、`runShellCommand` |
| `BrowserSandbox` | 浏览器导航、页面快照 | `browserNavigate` |

### 3. ToolkitInit —— 沙箱能力工具化

`ToolkitInit.RunPythonCodeTool(baseSandbox)` 等静态方法把沙箱操作包装成标准 `ToolCallback`，与本地函数工具无差别地交给 Agent 使用。

### 4. ReactAgent —— 工具编排者

`spring-ai-alibaba-agent-framework` 提供的 ReAct 智能体：模型推理 → 选择工具 → 执行 → 观察结果 → 继续推理，直到给出最终回答。声明为 prototype 作用域避免会话串扰。

## 运行

```bash
# 前提：本机 Docker 已启动；配置 AI_DASHSCOPE_API_KEY
mvn -pl spring-ai2-alibaba-example-sanbox spring-boot:run
```

首次触发沙箱工具会拉取沙箱镜像，需要等待一段时间。

## 接口速览（端口 8099）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/sanbox/health` | 健康检查 |
| GET | `/sanbox/tools` | 工具清单 |
| POST | `/sanbox/chat` | 聊天（自动路由到工具） |
| DELETE | `/sanbox/reset` | 重置会话 |

完整请求示例见 `api.http`。

## 试一试

| 输入 | 预期触发工具 |
| --- | --- |
| "计算 128 × 365" | `add/subtract/multiply/divide` |
| "杭州天气怎么样" | `getWeather` |
| "用 Python 算斐波那契第 30 项" | `runPythonCode` |
| "看看沙箱目录里有什么文件" | `runShellCommand` |
| "打开 example.com 告诉我标题" | `browserNavigate` |
