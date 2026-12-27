# Spring AI Alibaba 简介

Spring AI Alibaba 是阿里巴巴开源的 AI 应用开发框架，基于 Spring AI 构建，面向 Java 开发者提供 ChatClient、工具调用、RAG、Agent 编排、可观测性等能力。

# Agent 框架核心概念

ReactAgent 是「推理-行动」循环的 Agent：模型先思考是否需要调用工具，调用工具后把结果回填给模型，再决定下一步，直到给出最终答案。可通过 ReactAgent.builder() 设置 name、description、instruction、model、tools、hooks、interceptors、saver、outputKey 等属性。

SequentialAgent 是顺序编排 Agent：把多个子 Agent 按顺序串联执行，前一个 Agent 的输出会作为后续 Agent 的输入，适合「起草 → 审核 → 修订」这类流水线。

# 工具调用（Tool Calling）

在 Spring AI 中，可以用 @Tool 注解标注方法名与 description，再用 MethodToolCallbackProvider.builder().toolObjects(...).build().getToolCallbacks() 生成 ToolCallback 数组，最后通过 ReactAgent.builder().tools(...) 注册给 Agent。

# Skills 技能机制

Skills 是「渐进式披露」的提示词组织方式：技能目录下的 SKILL.md 包含名称、描述与操作步骤。SkillsInterceptor 或 SkillsAgentHook 负责把技能清单注入系统提示，模型在需要时再读取完整技能内容，避免一次性塞入大量上下文。
