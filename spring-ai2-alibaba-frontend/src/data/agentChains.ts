/**
 * 课程23~31 后端接口调用链路说明数据。
 * 每个接口按顺序列出「前端 → Spring MVC → Spring AI Alibaba Agent → 模型 → 工具/数据」实际用到的技术点，
 * 用于页面右侧的「调用链路说明」面板，辅助对照后端源码学习。
 */

export type ChainLayer =
  | 'frontend'
  | 'web'
  | 'agent'
  | 'model'
  | 'tool'
  | 'data'
  | 'protocol'
  | 'init'

export interface ChainStep {
  /** 组件 / 技术名，如 ReactAgent、DashScopeChatModel */
  tech: string
  /** 所属层次，决定左侧圆点颜色与标签 */
  layer: ChainLayer
  /** 技术归属说明，如 Spring AI Alibaba Agent / Spring AI */
  source?: string
  /** 在链路中的作用 */
  desc: string
}

export interface ApiChain {
  /** 链路标题，如「对话主链路」 */
  title: string
  /** HTTP 方法（WS / GET / POST / INIT） */
  method: string
  /** 后端接口路径 */
  path: string
  /** 后端端口 */
  port: string
  steps: ChainStep[]
}

export interface CourseChain {
  /** 一句话链路概括 */
  summary: string
  /** 该课程涉及的关键技术标签 */
  mainTechs: string[]
  chains: ApiChain[]
}

export const agentChains: Record<string, CourseChain> = {
  class23: {
    summary:
      '一次对话：Spring MVC 接收请求 → ReactAgent 驱动 ReAct 循环 → DashScopeChatModel 决定是否调工具 → @Tool 读写文件 → MemorySaver 记住上下文。',
    mainTechs: ['ReactAgent', 'DashScopeChatModel', 'Spring AI @Tool', 'ToolInterceptor', 'MemorySaver'],
    chains: [
      {
        title: '同步对话',
        method: 'POST',
        path: '/react/chat',
        port: '8106',
        steps: [
          { tech: 'Vue 页面（AgentChatPanel）', layer: 'frontend', source: 'Vue3 + fetch', desc: 'AgentChatPanel 提交用户问题到后端 POST /react/chat（8106）。' },
          { tech: 'ReactController.chat()', layer: 'web', source: 'Spring MVC', desc: '接收 { message, threadId }，构造 RunnableConfig 后调用 Agent。' },
          { tech: 'ReactAgent.invokeAndGetOutput()', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '核心入口：内部以 Graph 状态机驱动 ReAct「推理 → 行动 → 观察」循环，直到模型不再调用工具。' },
          { tech: 'MemorySaver', layer: 'agent', source: 'Spring AI Alibaba Graph Checkpoint', desc: '按 threadId 保存 / 恢复会话状态，同一 threadId 可实现多轮记忆。' },
          { tech: 'DashScopeChatModel', layer: 'model', source: 'Spring AI Alibaba DashScope（Spring AI ChatModel 抽象）', desc: '默认模型 qwen-plus，负责决定是否调用工具以及生成最终回答。' },
          { tech: 'read_file / write_file', layer: 'tool', source: 'Spring AI Tool Calling（@Tool + MethodToolCallbackProvider）', desc: 'FileReadTool / FileWriteTool 以 @Tool 声明并注册为 ToolCallback[]，只能访问沙箱目录 agent.workspace。' },
          { tech: 'LogToolInterceptor', layer: 'agent', source: 'Spring AI Alibaba ToolInterceptor', desc: '拦截 ToolCallRequest，在工具调用前后打印中文日志、耗时与结果。' },
          { tech: 'NodeOutput → ChatResponse', layer: 'web', source: 'Spring MVC', desc: 'AgentSupport.extractText() 从 state 输出提取最终文本，返回 { response, threadId, success }。' }
        ]
      },
      {
        title: '流式对话（SSE）',
        method: 'POST',
        path: '/react/chat/stream',
        port: '8106',
        steps: [
          { tech: 'ReactAgent.streamMessages()', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '返回 Flux<Message>，把 Agent 执行过程中的消息分片推送给调用方。' },
          { tech: 'text/event-stream', layer: 'web', source: 'Spring MVC（Reactor Flux）', desc: 'Controller 以 SSE 格式返回文本分片，前端逐块渲染。' }
        ]
      }
    ]
  },

  class24: {
    summary:
      'Agentic RAG：ReactAgent 自主决定何时调用 retrieve_knowledge → SimpleVectorStore 相似度检索 → 片段与来源文件名回填模型生成回答。',
    mainTechs: ['ReactAgent', 'DashScopeChatModel', 'SimpleVectorStore', 'EmbeddingModel', 'Spring AI @Tool'],
    chains: [
      {
        title: '知识问答',
        method: 'POST',
        path: '/rag/chat',
        port: '8106',
        steps: [
          { tech: 'Vue 页面（AgentChatPanel）', layer: 'frontend', source: 'Vue3 + fetch', desc: 'AgentChatPanel 提交用户问题到后端 POST /rag/chat（8106）。' },
          { tech: 'RagController.chat()', layer: 'web', source: 'Spring MVC', desc: '接收 { message, threadId }，调用 ragAgent 并提取最终回答。' },
          { tech: 'ReactAgent（ragAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '按系统提示先判断问题是否需要检索知识库，需要时才调用工具。' },
          { tech: 'retrieve_knowledge', layer: 'tool', source: 'Spring AI Tool Calling（@Tool）', desc: 'KnowledgeRetrievalTool 把检索封装成工具，入参为 query 与 topK。' },
          { tech: 'SimpleVectorStore.similaritySearch()', layer: 'data', source: 'Spring AI Vector Store', desc: '内存向量库按相似度检索 Document 片段，返回文本 + 元数据 source（文件名）。' },
          { tech: 'EmbeddingModel（text-embedding-v3）', layer: 'model', source: 'Spring AI EmbeddingModel / DashScope', desc: '对查询文本向量化后与库中向量做相似度匹配。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '结合检索片段组织中文回答，并要求在末尾列出参考文件名。' }
        ]
      },
      {
        title: '启动时知识入库（无接口）',
        method: 'INIT',
        path: '应用启动阶段',
        port: '8106',
        steps: [
          { tech: 'RagAgentConfig.loadDocuments()', layer: 'init', source: '业务代码 + Spring 资源加载', desc: '读取 classpath:knowledge/*.md，按空行切成段落，每段构造成 Spring AI Document 并附带 source 元数据。' },
          { tech: 'SimpleVectorStore.add()', layer: 'data', source: 'Spring AI Vector Store', desc: '调用 EmbeddingModel 向量化后写入内存向量库；未配置 API Key 时跳过并打印告警，不影响启动。' }
        ]
      }
    ]
  },

  class25: {
    summary:
      '自然语言查库：ReactAgent 驱动 ReAct 循环 → DashScopeChatModel 决策 → 4 个 @Tool 工具 → JdbcTemplate 查询 H2 内存库（只读校验）。',
    mainTechs: ['ReactAgent', 'DashScopeChatModel', 'Spring AI @Tool', 'MethodToolCallbackProvider', 'JdbcTemplate', 'H2'],
    chains: [
      {
        title: '自然语言查询',
        method: 'POST',
        path: '/sql/chat',
        port: '8106',
        steps: [
          { tech: 'Vue 页面（AgentChatPanel）', layer: 'frontend', source: 'Vue3 + fetch', desc: 'AgentChatPanel 提交自然语言问题到后端 POST /sql/chat（8106）。' },
          { tech: 'SqlController.chat()', layer: 'web', source: 'Spring MVC', desc: '接收 { message, threadId }，调用 sqlAgent 并提取回答。' },
          { tech: 'ReactAgent（sqlAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: 'ReAct 循环：由模型决定多次工具调用的顺序（看表 → 看字段 → 校验 → 执行）。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '理解中文问题、生成 SQL、根据工具结果决定下一步并用中文总结。' },
          { tech: 'Spring AI Tool Calling', layer: 'tool', source: 'Spring AI（@Tool + MethodToolCallbackProvider）', desc: '把 4 个业务工具转成 ToolCallback[] 注册到 ReactAgent.tools(...)。' },
          { tech: 'list_tables / get_schema', layer: 'tool', source: 'ListTablesTool / GetSchemaTool', desc: '查询 information_schema 获取表清单与字段结构（忽略大小写匹配 PUBLIC）。' },
          { tech: 'check_sql / execute_query', layer: 'tool', source: 'QueryCheckerTool / ExecuteQueryTool', desc: '校验只允许 SELECT/WITH 且不含写关键字，再执行只读查询，最多返回 10 行。' },
          { tech: 'JdbcTemplate', layer: 'data', source: 'Spring JDBC', desc: '执行 SQL 与元数据查询，把结果集转换为 List<Map> 返回给工具。' },
          { tech: 'H2 内存库', layer: 'data', source: 'H2 + Spring Boot spring.sql.init', desc: '应用启动时执行 classpath:sql/schema.sql 与 data.sql，初始化 customers / products / orders 三张表。' },
          { tech: 'NodeOutput → ChatResponse', layer: 'web', source: 'Spring MVC', desc: 'AgentSupport.extractText() 提取最终文本，返回 { response, threadId, success }。' }
        ]
      }
    ]
  },

  class26: {
    summary:
      'Skills 技能机制：SkillRegistry 扫描 SKILL.md 形成技能清单 → SkillsInterceptor(onDemand) 注入提示并提供 read_skill 工具 → ReactAgent 按需读取完整技能步骤。',
    mainTechs: ['ReactAgent', 'SkillsInterceptor', 'FileSystemSkillRegistry', 'DashScopeChatModel', 'SKILL.md'],
    chains: [
      {
        title: '技能清单',
        method: 'GET',
        path: '/skills/list',
        port: '8106',
        steps: [
          { tech: 'Vue 页面「刷新技能清单」', layer: 'frontend', source: 'Vue3 + fetch', desc: '页面加载或点击「刷新技能清单」时请求 GET /skills/list（8106）。' },
          { tech: 'SkillsController.list()', layer: 'web', source: 'Spring MVC', desc: '调用 SkillRegistry.listAll() 并映射为 [{ name, description }]。' },
          { tech: 'SkillRegistry.listAll()', layer: 'agent', source: 'Spring AI Alibaba Graph Skills 模块（FileSystemSkillRegistry）', desc: '扫描模块根目录 skills/*/SKILL.md 的 frontmatter，得到技能元数据清单。' }
        ]
      },
      {
        title: '技能对话',
        method: 'POST',
        path: '/skills/chat',
        port: '8106',
        steps: [
          { tech: 'Vue 页面（AgentChatPanel）', layer: 'frontend', source: 'Vue3 + fetch', desc: 'AgentChatPanel 提交用户问题到后端 POST /skills/chat（8106）。' },
          { tech: 'SkillsController.chat()', layer: 'web', source: 'Spring MVC', desc: '接收 { message, threadId }，调用 skillsAgent。' },
          { tech: 'ReactAgent（skillsAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '注册 SkillsInterceptor 提供的技能工具；模型匹配到技能后先读取 SKILL.md 再执行。' },
          { tech: 'SkillsInterceptor（onDemand=true）', layer: 'agent', source: 'Spring AI Alibaba Agent Interceptor', desc: '渐进式披露：把技能清单注入系统提示，并提供 search_skills / read_skill 等按需读取工具。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '根据用户请求判断是否命中技能，调用 read_skill 读取完整步骤并按其执行。' },
          { tech: 'read_skill → SKILL.md', layer: 'tool', source: 'Skills 技能工具 + FileSystemSkillRegistry', desc: '按技能名读取 skills/<name>/SKILL.md 正文（如 code-review、sql-tuning）。' }
        ]
      }
    ]
  },

  class27: {
    summary:
      '图结构可视化：后端构建 StateGraph / ReactAgent / SequentialAgent 并注册为 CompiledGraph bean → 页面调用 /graph/representation 导出 Mermaid 文本 → 前端 mermaid 依赖渲染流程图；Studio 自动装配 /chatui 调试台与图接口。',
    mainTechs: ['StateGraph', 'CompiledGraph.getGraph(MERMAID)', 'GraphRepresentation.Type', 'ReactAgent / SequentialAgent', 'spring-ai-alibaba-studio', 'Mermaid 前端渲染'],
    chains: [
      {
        title: '图列表与 Mermaid 导出',
        method: 'GET',
        path: '/graph/list + /graph/representation',
        port: '8107',
        steps: [
          { tech: 'Vue 页面（GraphStudioView）', layer: 'frontend', source: 'Vue3 + fetch', desc: '进入页面先请求 GET /graph/list（8107），选择图后请求 GET /graph/representation?name=xxx&type=MERMAID 或 PLANTUML。' },
          { tech: 'GraphExportController', layer: 'web', source: 'Spring MVC', desc: '注入 Studio 的 GraphLoader，按图名加载 CompiledGraph 并校验 type 参数（MERMAID / PLANTUML）。' },
          { tech: 'ContextScanningGraphLoader', layer: 'agent', source: 'spring-ai-alibaba-studio 自动装配', desc: '扫描容器内所有 CompiledGraph bean（自建工作流、ReactAgent 图、SequentialAgent 图），按 StateGraph 名称索引。' },
          { tech: 'CompiledGraph.getGraph(Type.MERMAID)', layer: 'agent', source: 'spring-ai-alibaba-graph-core', desc: '调用 MermaidGenerator 生成 flowchart 文本；PLANTUML 对应 PlantUMLGenerator，返回值是 GraphRepresentation record，用 content() 取文本。' },
          { tech: 'MermaidDiagram.vue（mermaid 依赖）', layer: 'frontend', source: 'Vue3 + mermaid npm 包', desc: '前端用 mermaid.render() 把 Mermaid 文本渲染成 SVG；PlantUML 只展示源码与复制按钮。' }
        ]
      },
      {
        title: 'Studio 调试台与图接口',
        method: 'GET',
        path: '/chatui + /graphs/{name}/representation',
        port: '8107',
        steps: [
          { tech: 'Vue 页面「Studio 调试台」页签', layer: 'frontend', source: 'Vue3 + iframe', desc: 'iframe 嵌入 http://localhost:8107/chatui，并提供「新窗口打开 Studio」按钮兜底。' },
          { tech: 'SaaStudioWebModuleAutoConfiguration', layer: 'agent', source: 'spring-ai-alibaba-studio 自动装配', desc: '引入 studio 依赖后自动扫描 com.alibaba.cloud.ai.agent.studio，注册内置调试 UI 与 REST 控制器。' },
          { tech: 'ChatUiRedirectController', layer: 'web', source: 'Spring MVC', desc: '/chatui 重定向到 jar 内 META-INF/resources/chatui/index.html（Next.js 静态应用）。' },
          { tech: 'GraphController（Studio）', layer: 'web', source: 'spring-ai-alibaba-studio', desc: 'GET /list-graphs 列出 CompiledGraph bean；GET /graphs/{graphName}/representation 返回 GraphResponse { mermaidSrc }。' },
          { tech: 'AgentController / ExecutionController', layer: 'web', source: 'spring-ai-alibaba-studio', desc: 'GET /list-apps 列出 Agent bean（mermaid_react_agent、outline_agent、writer_agent、article_agent）；POST /run_sse、/graph_run_sse 以 SSE 运行 Agent / 图。' }
        ]
      }
    ]
  },

  class28: {
    summary:
      '多 Agent 顺序编排：SequentialAgent 先执行 critic_agent（事实核查，可调 web_search）再执行 reviser_agent（最小化修订），ModelHook 在模型输出后做日志与标记清理。',
    mainTechs: ['SequentialAgent', 'ReactAgent × 2', 'ModelHook', 'WebSearchTool（Tavily）', 'DashScopeChatModel'],
    chains: [
      {
        title: '审校流水线',
        method: 'POST',
        path: '/auditor/chat',
        port: '8108',
        steps: [
          { tech: 'Vue 页面（LlmAuditorView）', layer: 'frontend', source: 'Vue3 + fetch', desc: '「开始审校」→ 请求 POST /auditor/chat（8108），提交 { question, answer }。' },
          { tech: 'AuditorController.chat()', layer: 'web', source: 'Spring MVC', desc: '拼装「问题 + 待审校答案」作为输入，调用 auditorAgent（SequentialAgent）。' },
          { tech: 'SequentialAgent（llm_auditor）', layer: 'agent', source: 'Spring AI Alibaba 流程 Agent（Flow Agent）', desc: '按顺序串联子 Agent：critic_agent → reviser_agent，共享同一份状态。' },
          { tech: 'critic_agent（ReactAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '拆解答案中的事实主张并逐条核验，判决：准确 / 不准确 / 有争议 / 不支持 / 不适用。' },
          { tech: 'web_search', layer: 'tool', source: 'Spring AI @Tool + Tavily REST API', desc: 'WebSearchTool 联网检索证据；未配置 TAVILY_API_KEY 时返回降级提示，模型注明「未联网核验」。' },
          { tech: 'CriticAgentHook', layer: 'agent', source: 'Spring AI Alibaba ModelHook（afterModel）', desc: '模型输出后记录 critic 审校结果日志。' },
          { tech: 'reviser_agent（ReactAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '依据核查发现对原答案做最小化修订，只保留准确内容并修正问题。' },
          { tech: 'ReviserAgentHook', layer: 'agent', source: 'Spring AI Alibaba ModelHook（afterModel）', desc: '清理修订结果中的 ---END-OF-EDIT--- 结束标记并写回 state。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '两个子 Agent 共用同一个 ChatModel 完成推理与生成。' },
          { tech: 'OverAllState → JSON', layer: 'web', source: 'Spring AI Alibaba Graph 状态对象', desc: '按 outputKey 取 critic_agent_output / reviser_agent_output，返回 { critic, revised } 等字段。' }
        ]
      }
    ]
  },

  class29: {
    summary:
      '业务客服 Agent：ReactAgent + MemorySaver 维持多轮对话 → 3 个 @Tool 预订工具 → FlightBookingService 内存数据；前端右侧通过 REST 接口对照查看数据变化。',
    mainTechs: ['ReactAgent', 'DashScopeChatModel', 'Spring AI @Tool', 'MemorySaver', 'FlightBookingService'],
    chains: [
      {
        title: '客服对话',
        method: 'POST',
        path: '/flight/chat',
        port: '8109',
        steps: [
          { tech: 'Vue 页面（AgentChatPanel）', layer: 'frontend', source: 'Vue3 + fetch', desc: 'AgentChatPanel 提交用户问题到后端 POST /flight/chat（8109）。' },
          { tech: 'FlightController.chat()', layer: 'web', source: 'Spring MVC', desc: '接收 { message, threadId }，调用 flightAgent 并返回最终回答。' },
          { tech: 'ReactAgent（flightAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '按系统提示必须调用工具查询 / 操作预订，不得编造预订信息。' },
          { tech: 'MemorySaver', layer: 'agent', source: 'Spring AI Alibaba Graph Checkpoint', desc: '按 threadId 保存多轮会话状态。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '理解用户诉求，选择调用查询 / 改期 / 取消工具并总结结果。' },
          { tech: 'BookingTools', layer: 'tool', source: 'Spring AI Tool Calling（@Tool）', desc: 'get_booking_details / change_booking_date / cancel_booking 三个工具，由 MethodToolCallbackProvider 注册。' },
          { tech: 'FlightBookingService', layer: 'data', source: '业务代码（ConcurrentHashMap）', desc: '内存保存演示预订，只允许「已确认」状态的预订改期或取消。' },
          { tech: 'NodeOutput → ChatResponse', layer: 'web', source: 'Spring MVC', desc: '提取 state 输出文本，返回 { response, threadId, success }。' }
        ]
      },
      {
        title: '预订列表 / 重置',
        method: 'GET',
        path: '/flight/bookings · /flight/reset',
        port: '8109',
        steps: [
          { tech: 'Vue 页面「刷新预订 / 重置演示数据」', layer: 'frontend', source: 'Vue3 + fetch', desc: '「刷新预订 / 重置演示数据」→ GET /flight/bookings、POST /flight/reset（8109）。' },
          { tech: 'FlightController.listBookings() / reset()', layer: 'web', source: 'Spring MVC', desc: '直接返回预订列表（List<Booking>）或重置演示数据，不经过大模型。' },
          { tech: 'FlightBookingService', layer: 'data', source: '业务代码', desc: 'listBookings() 排序返回全部预订；reset() 恢复 3 条初始演示数据。' }
        ]
      }
    ]
  },

  class30: {
    summary:
      'A2A 服务端：把 ReactAgent（SaaAgent）通过 spring-ai-alibaba-starter-a2a-nacos 自动暴露为 AgentCard + JSON-RPC 接口；关闭 Nacos，单机可运行。',
    mainTechs: ['ReactAgent（SaaAgent）', 'A2aServerAutoConfiguration', 'AgentCard', 'JSON-RPC', 'DashScopeChatModel'],
    chains: [
      {
        title: '服务信息（前端展示）',
        method: 'GET',
        path: '/a2a-server/info',
        port: '8110',
        steps: [
          { tech: 'Vue 页面（A2aView · 服务端页签）', layer: 'frontend', source: 'Vue3 + fetch', desc: '「刷新服务信息」→ GET /a2a-server/info（8110）。' },
          { tech: 'A2aServerInfoController.info()', layer: 'web', source: 'Spring MVC', desc: '读取 spring.ai.alibaba.a2a.server.card.* 配置与 server.port，返回 agentName / agentUrl / wellKnownUrl 等。' }
        ]
      },
      {
        title: 'AgentCard（服务发现）',
        method: 'GET',
        path: '/.well-known/agent.json',
        port: '8110',
        steps: [
          { tech: 'A2aServerAgentCardAutoConfiguration', layer: 'protocol', source: 'spring-ai-alibaba-starter-a2a-nacos 自动装配', desc: '扫描容器中的 Agent Bean，结合 server.card.* 配置生成 A2A 规范的 AgentCard。' },
          { tech: 'Agent rootAgent（ReactAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: 'A2aServerApplication 中注册的 @Primary Agent，name=SaaAgent、outputKey=messages。' }
        ]
      },
      {
        title: 'A2A JSON-RPC 调用入口',
        method: 'POST',
        path: '/a2a',
        port: '8110',
        steps: [
          { tech: 'A2aServerAutoConfiguration', layer: 'protocol', source: 'spring-ai-alibaba-starter-a2a-nacos', desc: '注册 RouterFunction 作为 JSON-RPC 路由，接收 A2A 协议请求（由客户端页签发起）。' },
          { tech: 'MultiAgentRequestRouter', layer: 'protocol', source: 'A2A Core（com.alibaba.cloud.ai.a2a.core）', desc: '按 AgentCard 名称把请求路由到对应的 Agent。' },
          { tech: 'SaaAgent（ReactAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '执行问答：按系统提示只回答 Spring AI Alibaba 相关问题。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '生成最终中文回答，并以 A2A 响应结构返回给客户端。' }
        ]
      }
    ]
  },

  class30Client: {
    summary:
      'A2A 客户端：A2aRemoteAgent 读取静态 AgentCard（指向 8110）→ 把问题转成 A2A JSON-RPC 请求 → 服务端 SaaAgent 回答 → 客户端取最后一条助手消息返回。',
    mainTechs: ['A2aRemoteAgent', 'AgentCardProvider', 'A2A JSON-RPC', 'io.a2a 协议', 'ReactAgent（远程）'],
    chains: [
      {
        title: '同步调用',
        method: 'POST',
        path: '/a2a-client/chat',
        port: '8111',
        steps: [
          { tech: 'Vue 页面（AgentChatPanel）', layer: 'frontend', source: 'Vue3 + fetch', desc: 'AgentChatPanel 提交用户问题到后端 POST /a2a-client/chat（8111）。' },
          { tech: 'A2aClientController.chat()', layer: 'web', source: 'Spring MVC', desc: '调用 rootAgent.invoke(message)，从 OverAllState 的 messages 中取最后一条 AssistantMessage。' },
          { tech: 'A2aRemoteAgent（rootAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架（com.alibaba.cloud.ai.graph.agent.a2a）', desc: '本身不做本地推理的远程 Agent 节点，负责把输入交给 A2A 客户端发送并接收结果。' },
          { tech: 'AgentCardProvider（静态 AgentCard）', layer: 'protocol', source: 'spring-ai-alibaba-starter-a2a-nacos 自动装配', desc: '由 spring.ai.alibaba.a2a.client.card.* 配置生成，url 指向 http://127.0.0.1:8110/a2a（关闭 Nacos 发现）。' },
          { tech: 'A2A JSON-RPC 客户端', layer: 'protocol', source: 'A2A 协议（io.a2a）', desc: '按 A2A 协议向服务端 POST /a2a 发送请求并解析响应。' },
          { tech: 'SaaAgent（ReactAgent）', layer: 'agent', source: '服务端页签（spring-ai-alibaba-example-agent-a2a-server）', desc: '远程执行：服务端 ReactAgent + DashScopeChatModel 生成回答后返回。' }
        ]
      },
      {
        title: '流式调用（SSE）',
        method: 'POST',
        path: '/a2a-client/stream',
        port: '8111',
        steps: [
          { tech: 'A2aClientController.stream()', layer: 'web', source: 'Spring MVC + Reactor Flux', desc: '以 text/event-stream 返回文本分片。' },
          { tech: 'A2aRemoteAgent.stream()', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '按节点输出转发远程结果，兼容 StreamingOutput.chunk() 与 messages 状态。' }
        ]
      }
    ]
  },

  class31: {
    summary:
      '框架事件流版语音助手：WebSocket 收文本或 PCM 音频 → TranscriptionModel（fun-asr-realtime）识别 → ReactAgent 客服推理（查预订/改期）→ TextToSpeechModel（qwen-audio-3.1-tts-flash）合成 → 事件 JSON 推回前端播放。',
    mainTechs: ['ReactAgent', 'TranscriptionModel（fun-asr-realtime）', 'TextToSpeechModel（qwen-audio-3.1-tts-flash）', 'DashScopeChatModel', 'WebSocket', 'Spring AI Audio'],
    chains: [
      {
        title: 'WebSocket 语音链路',
        method: 'WS',
        path: '/ws/voice/framework',
        port: '8112',
        steps: [
          { tech: 'Vue 页面（VoiceAssistantPanel）', layer: 'frontend', source: 'Vue3 + WebSocket + Web Audio', desc: '连接后端 WebSocket /ws/voice/framework（8112）；文本帧发送文字，二进制帧发送浏览器录制的 PCM 16k 音频。' },
          { tech: 'VoiceWebSocketHandler', layer: 'web', source: 'Spring WebSocket（AbstractWebSocketHandler）', desc: '接收文本帧 / 二进制帧，订阅事件流并以 JSON 文本帧推送事件。' },
          { tech: 'VoiceFrameworkPipeline', layer: 'agent', source: '业务代码：STT → Agent → TTS 编排', desc: '事件流顺序：stt_chunk → stt_output → agent_chunk → agent_end → tts_chunk。' },
          { tech: 'TranscriptionModel（fun-asr-realtime）', layer: 'model', source: 'Spring AI Audio 抽象（DashScope Starter 自动装配）', desc: '语音识别：把 PCM 16k 音频流转换为文本（DashScopeAudioTranscriptionOptions）。' },
          { tech: 'VoiceAgentService → ReactAgent（voiceAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '语音客服 Agent：MemorySaver 记忆 + 工具调用，输出口语化纯文本。' },
          { tech: 'query_booking / change_flight_date', layer: 'tool', source: 'Spring AI Tool Calling（@Tool）', desc: 'BookingTool / FlightChangeTool 查询预订（0001 / 0002）与修改航班日期。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '生成语音客服回复文本。' },
          { tech: 'TextToSpeechModel（qwen-audio-3.1-tts-flash）', layer: 'model', source: 'Spring AI Audio 抽象（DashScope Starter 自动装配）', desc: '语音合成：模型 qwen-audio-3.1-tts-flash、音色 longanhuan_v3.1，输出 PCM 16k 音频片段（DashScopeAudioSpeechOptions）。' },
          { tech: 'TTSChunkEvent → Web Audio', layer: 'frontend', source: '事件 JSON + AudioContext', desc: '前端把 base64 PCM 解码后按 16k 采样率顺序播放。' }
        ]
      },
      {
        title: '语音合成试听 / 状态',
        method: 'POST',
        path: '/voice/framework/tts · /voice/status',
        port: '8112',
        steps: [
          { tech: 'VoiceController.frameworkTts()', layer: 'web', source: 'Spring MVC', desc: '「文字转语音试听」→ 调用 VoiceFrameworkPipeline.synthesize(text)，返回 audioBase64（PCM 16k）。' },
          { tech: 'TextToSpeechModel.stream()', layer: 'model', source: 'Spring AI Audio / DashScopeAudioSpeechOptions', desc: '把文本合成为音频流并拼接为完整 PCM 字节。' },
          { tech: 'VoiceController.status()', layer: 'web', source: 'Spring MVC', desc: 'GET /voice/status 返回两套语音实现的接口清单、模型与 apiKeyConfigured。' }
        ]
      }
    ]
  },

  class31Sdk: {
    summary:
      'DashScope SDK 版语音助手：WebSocket 收到 PCM 音频 → dashscope-sdk-java Recognition（fun-asr-realtime）识别 → 同一个 ReactAgent 推理 → SpeechSynthesizer（cosyvoice-v3-flash）合成 → 事件 JSON 推回前端。',
    mainTechs: ['ReactAgent（复用）', 'dashscope-sdk-java Recognition（fun-asr-realtime）', 'dashscope-sdk-java SpeechSynthesizer（cosyvoice-v3-flash）', 'WebSocket', 'DashScopeChatModel'],
    chains: [
      {
        title: 'WebSocket 语音链路（SDK 版）',
        method: 'WS',
        path: '/ws/voice/sdk',
        port: '8112',
        steps: [
          { tech: 'Vue 页面（VoiceAssistantPanel）', layer: 'frontend', source: 'Vue3 + WebSocket + Web Audio', desc: '连接后端 WebSocket /ws/voice/sdk（8112）；文本帧发送文字，二进制帧发送 PCM 16k 音频。' },
          { tech: 'VoiceWebSocketHandler（mode=sdk）', layer: 'web', source: 'Spring WebSocket', desc: '把消息交给 VoiceSdkPipeline 并推送 JSON 事件。' },
          { tech: 'VoiceSdkPipeline', layer: 'agent', source: '业务代码：SDK 识别/合成 + Agent 编排', desc: '与框架版共用同一套事件模型（stt / agent / tts）。' },
          { tech: 'Recognition（fun-asr-realtime）', layer: 'data', source: 'dashscope-sdk-java（非 Spring AI 抽象）', desc: 'VoiceSdkPipeline → DashScopeSdkSpeechService.transcribe()：把 PCM 16k 音频通过 Flowable<ByteBuffer> 送入 SDK 识别。' },
          { tech: 'VoiceAgentService → ReactAgent（voiceAgent）', layer: 'agent', source: 'Spring AI Alibaba Agent 框架', desc: '与框架版复用同一个 voiceAgent：MemorySaver + 工具调用。' },
          { tech: 'query_booking / change_flight_date', layer: 'tool', source: 'Spring AI Tool Calling（@Tool）', desc: 'BookingTool / FlightChangeTool 查询预订与修改航班日期。' },
          { tech: 'DashScopeChatModel（qwen-plus）', layer: 'model', source: 'Spring AI Alibaba DashScope', desc: '生成语音客服回复文本。' },
          { tech: 'SpeechSynthesizer（cosyvoice-v3-flash）', layer: 'data', source: 'dashscope-sdk-java（ResultCallback 流式回调）', desc: 'DashScopeSdkSpeechService.synthesize()：模型 cosyvoice-v3-flash、音色 longanyang、PCM 16k，逐帧回调音频 via TTSChunkEvent。' },
          { tech: 'TTSChunkEvent → Web Audio', layer: 'frontend', source: '事件 JSON + AudioContext', desc: '前端解码 base64 PCM 并顺序播放。' }
        ]
      },
      {
        title: '语音合成试听 / 状态（SDK 版）',
        method: 'POST',
        path: '/voice/sdk/tts · /voice/status',
        port: '8112',
        steps: [
          { tech: 'VoiceController.sdkTts()', layer: 'web', source: 'Spring MVC', desc: 'POST /voice/sdk/tts → VoiceSdkPipeline.synthesize(text) 返回 audioBase64（PCM 16k）。' },
          { tech: 'DashScopeSdkSpeechService.synthesize()', layer: 'data', source: 'dashscope-sdk-java SpeechSynthesizer', desc: '调用 SpeechSynthesizer.call(param, ResultCallback) 收集音频帧。' },
          { tech: 'VoiceController.status()', layer: 'web', source: 'Spring MVC', desc: 'GET /voice/status 返回服务状态、模型与 API Key 配置情况。' }
        ]
      }
    ]
  }
}
