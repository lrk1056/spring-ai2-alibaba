# ReactAgent 使用要点

创建 ReactAgent 的基本写法：ReactAgent.builder().name("myAgent").description("描述").instruction("系统提示词").model(chatModel).tools(tools).build()。

# 记忆与多轮对话

ReactAgent 通过 RunnableConfig.builder().threadId(threadId).build() 传入会话标识，再配合 saver(new MemorySaver()) 即可实现多轮对话记忆；相同 threadId 的调用会共享上下文。

# 工具拦截器

ToolInterceptor 可以在工具调用前后插入日志、权限校验或结果脱敏逻辑，实现 interceptToolCall(ToolCallRequest request, ToolCallHandler handler) 方法即可，通过 ReactAgent.builder().interceptors(...) 注册。

# 降级提示

如果调用模型时报 401 或 API key 相关错误，请检查环境变量 AI_DASHSCOPE_API_KEY 是否已正确配置。
