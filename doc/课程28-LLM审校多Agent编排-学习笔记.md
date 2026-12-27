# 课程28 · LLM 审校多 Agent 编排（LLM Auditor）— 学习笔记

## 目标
用顺序编排（SequentialAgent）实现「事实核查 → 答案修订」的多 Agent 流水线，并学习 Hook 与联网搜索工具的接入方式。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-auditor`（端口 8108）
- 配置：`com.lrk.agent.auditor.config.AuditorAgentConfig`
  - `critic_agent`：逐条拆解事实主张，判决只能是 准确 / 不准确 / 有争议 / 不支持 / 不适用，可调用 `web_search`
  - `reviser_agent`：只做最小化修订，输出修订后的最终答案
  - `auditorAgent`：`SequentialAgent.builder().subAgents(List.of(criticAgent, reviserAgent)).build()`
- Hook：`hook.CriticAgentHook`（记录审校输出日志）、`hook.ReviserAgentHook`（清除 `---END-OF-EDIT---` 标记）
- 工具：`tool.WebSearchTool`（Tavily `https://api.tavily.com/search`）
- 接口：`controller.AuditorController` → `POST /auditor/chat`

## 核心要点
1. 两个子 Agent 用 `outputKey("critic_agent_output")` / `outputKey("reviser_agent_output")` 把输出写入共享 state，控制器用 `state.value(key, AssistantMessage.class)` 取出。
2. `ModelHook` 在模型调用前后介入：`beforeModel` / `afterModel` 返回 `CompletableFuture<Map<String, Object>>`，更新 state 字段。
3. 未配置 `TAVILY_API_KEY` 时 `web_search` 工具返回明确提示，让模型基于已有知识判断并注明「未联网核验」。

## 接口示例
```json
POST /auditor/chat
{
  "question": "谁是美国第一任总统？",
  "answer": "乔治·华盛顿是美国第一任总统，他于 1789 年成为美国首任总统。"
}
```

## 前端
页面 `/class28`（`LlmAuditorView.vue`）：表单输入问题与待审答案，分别展示原始答案、critic 核查发现与 reviser 修订结果。

## 降级与配置
- 必需：`AI_DASHSCOPE_API_KEY`；可选：`TAVILY_API_KEY`（联网核验）。
