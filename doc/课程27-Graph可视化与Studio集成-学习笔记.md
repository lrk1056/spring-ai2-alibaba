# 课程27 · Graph 可视化（Mermaid / PlantUML 导出）与 Studio 集成 — 学习笔记

## 目标
学习 `spring-ai-alibaba-graph-core` 的图结构导出能力，以及 `spring-ai-alibaba-studio` 的嵌入式调试台：

- 用 `CompiledGraph.getGraph(GraphRepresentation.Type.MERMAID)` 把 StateGraph / Agent 内部图导出为 Mermaid 文本；
- 对比 `MERMAID` 与 `PLANTUML` 两种 `GraphRepresentation.Type`；
- 把 `ReactAgent`、`SequentialAgent` 的内部图也导出，理解 ReAct 循环和顺序编排的图结构；
- 引入 `spring-ai-alibaba-studio`，使用它自动装配的 `/chatui` 调试台与 `/list-apps`、`/list-graphs`、`/graphs/{name}/representation` 等接口；
- 前端页面用 `mermaid` 依赖离线渲染流程图，并提供 Studio 调试台入口。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-graph`（端口 8107）
- 启动类：`com.lrk.agent.graph.GraphApplication`
- 自建工作流：`com.lrk.agent.graph.config.GraphWorkflowConfig`
  - `article_workflow`：`outline`（提纲）→ `draft`（初稿）→ `review`（审校）→ 条件边（`PASS` 结束 / `FAIL` 进入 `revise`）→ `revise`（修订）→ 结束
- Agent 图：`com.lrk.agent.graph.config.AgentGraphConfig`
  - `mermaidReactAgent`（`mermaid_react_agent`）：ReactAgent + `word_count` 工具，演示 `agent ↔ tools` 循环
  - `outlineAgent` / `writerAgent` → `articleAgent`（`article_agent`）：SequentialAgent 顺序编排
  - `mermaidReactAgentGraph` / `articleAgentGraph`：把 `agent.getAndCompileGraph()` 注册为 `CompiledGraph` bean
- 工具：`com.lrk.agent.graph.tools.WordCountTool`（`@Tool(name = "word_count")`）
- 接口：`com.lrk.agent.graph.controller.GraphExportController`
  - `GET /graph/list`：列出全部图（复用 Studio 的 `GraphLoader`）
  - `GET /graph/representation?name=xxx&type=MERMAID|PLANTUML`：导出图文本
- 响应模型：`com.lrk.agent.graph.model.GraphItem`、`GraphView`（record）
- 调试接口：模块根目录 `graph-api.http`

## 核心依赖
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
</dependency>
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-starter-dashscope</artifactId>
</dependency>
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-agent-framework</artifactId>
</dependency>
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-graph-core</artifactId>
</dependency>
<!-- 课程27 核心：Studio 调试台与图接口 -->
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-studio</artifactId>
</dependency>
```
`spring-ai-alibaba-studio` 的版本由根 POM 导入的 `spring-ai-alibaba-bom` 统一管理（2.1.0.1），子模块无需写版本号。

## 关键配置
`application.yaml`：
```yaml
server:
  port: 8107

spring:
  application:
    name: spring-ai-alibaba-example-agent-graph
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY:}
      chat:
        model: qwen-plus

logging:
  level:
    com.lrk: INFO
    com.alibaba.cloud.ai.graph.agent: INFO
```
- 导出 Mermaid / PlantUML 图**不需要调用模型**，未配置 `AI_DASHSCOPE_API_KEY` 也能启动并导出图；
- 只有运行 `article_workflow` 或 Agent（Studio 的 `/run_sse`、`/graph_run_sse`）时才需要模型密钥。

## 核心代码讲解

### 1. 自建 StateGraph 并注册为 CompiledGraph bean
```java
StateGraph graph = new StateGraph(WORKFLOW_NAME, keyStrategyFactory)
        .addNode("outline", AsyncNodeAction.node_async(state -> ...))
        .addNode("draft", AsyncNodeAction.node_async(state -> ...))
        .addNode("review", AsyncNodeAction.node_async(state -> ...))
        .addNode("revise", AsyncNodeAction.node_async(state -> ...))
        .addEdge(START, "outline")
        .addEdge("outline", "draft")
        .addEdge("draft", "review")
        .addConditionalEdges("review",
                AsyncEdgeAction.edge_async(state -> {
                    String review = state.value("review").map(String::valueOf).orElse("");
                    return review.toUpperCase().contains("PASS") ? "pass" : "revise";
                }),
                Map.of("pass", END, "revise", "revise"))
        .addEdge("revise", END);

return graph.compile();
```
要点：
- 节点用 `AsyncNodeAction.node_async(NodeAction)` 包装同步逻辑，返回 `Map<String, Object>` 更新 state；
- 条件边用 `addConditionalEdges(节点, AsyncEdgeAction.edge_async(EdgeAction), Map.of(分支名, 目标节点))`，Mermaid 里能看到分支箭头；
- `state` 的键需要在 `KeyStrategyFactoryBuilder` 里注册 `ReplaceStrategy`，否则写不进去；
- 返回的 `CompiledGraph` 注册为 Spring bean 后，Studio 的 `ContextScanningGraphLoader` 会自动发现它。

### 2. ReactAgent / SequentialAgent 的内部图
```java
@Bean
public CompiledGraph mermaidReactAgentGraph(ReactAgent mermaidReactAgent) {
    return mermaidReactAgent.getAndCompileGraph();
}

@Bean
public CompiledGraph articleAgentGraph(SequentialAgent articleAgent) {
    return articleAgent.getAndCompileGraph();
}
```
- `Agent` 抽象类提供 `getGraph()`（返回 `StateGraph`）和 `getAndCompileGraph()`（返回 `CompiledGraph`）；
- `ReactAgent` 的内部图名为 agent 的 `name()`，节点包含 `agent_model` 与 `agent_tool`，导出 Mermaid 能看到 ReAct 循环；
- `SequentialAgent extends FlowAgent extends Agent`，内部图由 `FlowGraphBuilder` 按 `name()` 构建，导出后能看到子 Agent 的顺序连线。

### 3. 图文本导出
```java
CompiledGraph graph = graphLoader.loadGraph(name);
String title = graph.stateGraph != null ? graph.stateGraph.getName() : name;
GraphRepresentation representation = graph.getGraph(GraphRepresentation.Type.MERMAID, title);
return new GraphView(name, "MERMAID", representation.content());
```
- `GraphRepresentation` 是 record，取文本用 `content()`；
- `GraphRepresentation.Type` 只有两个枚举：`MERMAID`、`PLANTUML`（内部对应 `MermaidGenerator`、`PlantUMLGenerator`），没有 DOT / Graphviz；
- 重载：`getGraph(Type)`、`getGraph(Type, title)`、`getGraph(Type, title, boolean)`。

### 4. Studio 自动装配的内容
引入 `spring-ai-alibaba-studio` 后，`SaaStudioWebModuleAutoConfiguration` 会扫描 `com.alibaba.cloud.ai.agent.studio` 包，自动注册：

| 路径 | 说明 |
| --- | --- |
| `GET /chatui` | 重定向到内置 Next.js 调试台 `/chatui/index.html` |
| `GET /list-apps` | 列出容器中所有 `Agent` bean（按 `agent.name()`） |
| `GET /list-graphs` | 列出容器中所有 `CompiledGraph` bean |
| `GET /graphs/{graphName}/representation` | 返回该图的 Mermaid 文本（`GraphResponse.mermaidSrc`） |
| `POST /run_sse`、`/run_sse/v2` | 运行 Agent（SSE 流式） |
| `POST /graph_run_sse`、`/graph_run_sse/v2` | 运行图（SSE 流式） |
| `/apps/{appName}/users/{userId}/threads` 等 | 会话线程管理 |

`StudioLoaderAutoConfiguration` 默认注册两个 Loader：
- `ContextScanningAgentLoader`：扫描所有 `Agent` bean；
- `ContextScanningGraphLoader`：扫描所有 `CompiledGraph` bean。

本模块的 `GraphExportController` 直接注入 Studio 的 `GraphLoader`，所以 `/graph/list` 与 Studio 的 `/list-graphs` 返回同一批图。

## 接口说明

### GET /graph/list
返回容器中所有图：
```json
[
  { "name": "article_workflow", "description": "自建 StateGraph：提纲 → 初稿 → 审校（条件边）→ 修订" },
  { "name": "mermaid_react_agent", "description": "ReactAgent：ReAct 循环（agent ↔ tools）" },
  { "name": "article_agent", "description": "SequentialAgent：outline_agent → writer_agent 顺序编排" }
]
```

### GET /graph/representation?name=article_workflow&type=MERMAID
返回图文本：
```json
{
  "name": "article_workflow",
  "type": "MERMAID",
  "content": "---\ntitle: article_workflow\n---\nflowchart TD\n..."
}
```
- `name` 必填，`type` 可选，默认 `MERMAID`，可选 `PLANTUML`；
- 图不存在返回 404，`type` 非法返回 400。

### Studio 接口
- `GET /list-apps`、`GET /list-graphs`、`GET /graphs/article_workflow/representation`；
- `POST /run_sse`、`POST /graph_run_sse` 的请求体见 `graph-api.http`；
- 浏览器直接访问 `http://localhost:8107/chatui` 使用 Studio 调试台。

## api.http 使用说明
模块根目录 `graph-api.http` 覆盖全部接口：
1. `/graph/list`
2. `/graph/representation`（Mermaid / PlantUML，三种图）
3. Studio 的 `/list-apps`、`/list-graphs`、`/graphs/{name}/representation`
4. Studio 的 `/run_sse`、`/graph_run_sse`（需要 `AI_DASHSCOPE_API_KEY`）

## 编译、启动、验证
```bash
# 编译
mvn -DskipTests -pl spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-graph -am compile

# 启动（模块目录下）
mvn -pl spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-graph spring-boot:run

# 验证
curl http://localhost:8107/graph/list
curl "http://localhost:8107/graph/representation?name=article_workflow&type=MERMAID"
curl http://localhost:8107/list-graphs
```
启动日志出现 `✅ Spring AI Alibaba Studio module loaded!` 说明 Studio 自动装配生效。

## 前端
页面 `/class27`（`GraphStudioView.vue`）：
- 「Mermaid 渲染（自研）」页签：下拉选择图与格式，调用 `/api/class27/graph/representation`，用 `mermaid` npm 依赖渲染流程图，并展示原始 Mermaid / PlantUML 源码与复制按钮；
- 「Studio 调试台」页签：iframe 嵌入 `http://localhost:8107/chatui`，同时提供「新窗口打开 Studio」按钮兜底；
- 右侧「调用链路说明」面板展示本页接口对应的技术点。

## 踩坑与注意事项
1. **Studio 的 `/list-graphs` 只扫描 `CompiledGraph` bean**：如果只定义 `ReactAgent` / `SequentialAgent` 这类 `Agent` bean，`/list-apps` 有值但 `/list-graphs` 为空。需要把 `agent.getAndCompileGraph()` 注册为 `CompiledGraph` bean，图页面才能看到 Agent 内部图。
2. **图名称来自 `StateGraph.getName()`**：自定义 `StateGraph` 构造时传入的名字、Agent 的 `name()` 就是 `/graphs/{graphName}/representation` 里的 `graphName`，重名会导致 Studio 只保留第一个。
3. **Studio 前端资源是绝对路径**：`/chatui/index.html` 引用 `/chatui/_next/...`，接口调用也是根路径 `/list-apps`、`/graphs/...`，所以直接访问后端端口或 iframe 嵌入最省事，不要挂到其他路径前缀下。
4. **Studio 的 `/chatui` 调试台与自研 Vue 页面并存**：Studio 是 jar 内置的独立 Next.js 应用，不是 Vue 组件，只能 iframe 或新窗口打开。
5. **导出图不需要 API Key**：构图与 `getGraph(MERMAID)` 都是纯本地操作，只有运行图/Agent 时才调用 DashScope 模型。
