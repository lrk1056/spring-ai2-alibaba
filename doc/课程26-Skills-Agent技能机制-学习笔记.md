# 课程26 · Skills Agent 技能机制 — 学习笔记

## 目标
理解「渐进式披露」的技能机制：技能清单常驻系统提示，技能完整步骤（SKILL.md）由模型按需读取，避免上下文膨胀。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-core`（端口 8106）
- 配置：`com.lrk.agent.core.skills.SkillsAgentConfig`
  - `SkillRegistry`：`FileSystemSkillRegistry.builder().projectSkillsDirectory(...).autoLoad(true).build()`
  - `SkillsInterceptor.builder().skillRegistry(...).onDemand(true).build()`
  - Agent 同时注册 `interceptor.getTools()`（按需读技能的工具）与 `interceptors(interceptor)`
- 接口：`skills.SkillsController` → `GET /skills/list`、`POST /skills/chat`
- 技能文件：模块根目录 `skills/code-review/SKILL.md`、`skills/sql-tuning/SKILL.md`
  （frontmatter 包含 `name` 与 `description`，正文是操作步骤）

## 核心要点
1. 技能目录默认 `./skills`，可用 `skill.project-dir` 或环境变量 `SKILL_PROJECT_DIR` 指定；配置类会优先按模块根目录解析相对路径。
2. `onDemand=true` 时模型先看到技能摘要，匹配到技能时再读取完整内容并严格按步骤执行。
3. 技能由纯 Markdown 文件定义，新增技能只需在 `skills/` 下新建目录与 `SKILL.md`，无需改代码。

## 接口示例
```json
POST /skills/chat
{ "message": "请评审这段代码：public int div(int a,int b){return a/b;}", "threadId": "skills-demo-1" }
```

## 前端
页面 `/class26`（`SkillsAgentView.vue`）：顶部展示 `/skills/list` 返回的技能清单，下方为对话区。

## 降级与配置
- 技能目录不存在时启动只打印告警，`/skills/list` 返回空列表；模型调用需要 `AI_DASHSCOPE_API_KEY`。
