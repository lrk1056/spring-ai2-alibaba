import { createRouter, createWebHistory } from 'vue-router'

/**
 * 路由按课程编号命名：/class1 ~ /class12，一眼能对应课程顺序。
 * 旧的语义化地址保留为 301 式重定向，避免书签和文档里的链接失效。
 */
const routes = [
  { path: '/', redirect: '/class1' },

  { path: '/class1', name: 'class1', component: () => import('../views/ChatView.vue'), meta: { title: '课程1 · 基础聊天' } },
  { path: '/class2', name: 'class2', component: () => import('../views/PromptView.vue'), meta: { title: '课程2 · 提示词与模板' } },
  { path: '/class3', name: 'class3', component: () => import('../views/StructuredView.vue'), meta: { title: '课程3 · 结构化输出' } },
  { path: '/class4', name: 'class4', component: () => import('../views/MemoryView.vue'), meta: { title: '课程4 · 内存会话' } },
  { path: '/class5', name: 'class5', component: () => import('../views/MemoryRedisView.vue'), meta: { title: '课程5 · Redis 会话' } },
  { path: '/class6', name: 'class6', component: () => import('../views/MemoryMysqlView.vue'), meta: { title: '课程6 · MySQL 会话' } },
  { path: '/class7', name: 'class7', component: () => import('../views/ToolsView.vue'), meta: { title: '课程7 · 工具调用' } },
  { path: '/class8', name: 'class8', component: () => import('../views/McpView.vue'), meta: { title: '课程8 · MCP' } },
  { path: '/class9', name: 'class9', component: () => import('../views/VectorView.vue'), meta: { title: '课程9 · 向量检索' } },
  { path: '/class10', name: 'class10', component: () => import('../views/SkillView.vue'), meta: { title: '课程10 · 技能 Skill' } },
  { path: '/class11', name: 'class11', component: () => import('../views/MilvusView.vue'), meta: { title: '课程11 · Milvus 向量库与 RAG' } },
  { path: '/class12', name: 'class12', component: () => import('../views/DecisionView.vue'), meta: { title: '课程12 · 决策模型' } },
  { path: '/class13', name: 'class13', component: () => import('../views/SimpleRagView.vue'), meta: { title: '课程13 · RAG 问答', hideHeader: true } },
  { path: '/class14', name: 'class14', component: () => import('../views/ComplianceAgentView.vue'), meta: { title: '课程14 · 百炼应用内容合规审核', hideHeader: true } },
  { path: '/class15', name: 'class15', component: () => import('../views/MultimodalView.vue'), meta: { title: '课程15 · 多模态', hideHeader: true } },
  { path: '/class16', name: 'class16', component: () => import('../views/EvaluationView.vue'), meta: { title: '课程16 · 质量评估' } },
  { path: '/class17', name: 'class17', component: () => import('../views/SanboxView.vue'), meta: { title: '课程17 · 沙箱工具' } },
  { path: '/class18', name: 'class18', component: () => import('../views/EsRagView.vue'), meta: { title: '课程18 · Elasticsearch 混合检索 RAG' } },
  { path: '/class19', name: 'class19', component: () => import('../views/SqlView.vue'), meta: { title: '课程19 · NL2SQL 自然语言查库' } },
  { path: '/class20', name: 'class20', component: () => import('../views/Nl2SqlView.vue'), meta: { title: '课程20 · NL2SQL 完整链路与 Graph 编排' } },
  { path: '/class21', name: 'class21', component: () => import('../views/ObservabilityView.vue'), meta: { title: '课程21 · 可观测性（Observation + Zipkin）' } },
  { path: '/class22', name: 'class22', component: () => import('../views/McpAuthView.vue'), meta: { title: '课程22 · MCP 鉴权双模式' } },
  // 课程23~31：Agent 与语音助手示例
  { path: '/class23', name: 'class23', component: () => import('../views/ReactAgentView.vue'), meta: { title: '课程23 · ReactAgent 工具与记忆' } },
  { path: '/class24', name: 'class24', component: () => import('../views/RagAgentView.vue'), meta: { title: '课程24 · RAG Agent 知识问答' } },
  { path: '/class25', name: 'class25', component: () => import('../views/SqlAgentView.vue'), meta: { title: '课程25 · SQL Agent 自然语言查库' } },
  { path: '/class26', name: 'class26', component: () => import('../views/SkillsAgentView.vue'), meta: { title: '课程26 · Skills Agent 技能机制' } },
  { path: '/class27', name: 'class27', component: () => import('../views/GraphStudioView.vue'), meta: { title: '课程27 · Graph 可视化与 Studio 集成' } },
  { path: '/class28', name: 'class28', component: () => import('../views/LlmAuditorView.vue'), meta: { title: '课程28 · LLM 审校多 Agent 编排' } },
  { path: '/class29', name: 'class29', component: () => import('../views/FlightBookingView.vue'), meta: { title: '课程29 · 航班预订客服' } },
  { path: '/class30', name: 'class30', component: () => import('../views/A2aView.vue'), meta: { title: '课程30 · A2A 服务端 / 客户端' } },
  { path: '/class31', name: 'class31', component: () => import('../views/VoiceAssistantView.vue'), meta: { title: '课程31 · 语音助手（框架事件流 / DashScope SDK）' } },

  // 兼容旧地址
  { path: '/class32', redirect: '/class31' },
  { path: '/class33', redirect: '/class31' },
  { path: '/chat', redirect: '/class1' },
  { path: '/prompt', redirect: '/class2' },
  { path: '/structured', redirect: '/class3' },
  { path: '/memory', redirect: '/class4' },
  { path: '/memory-redis', redirect: '/class5' },
  { path: '/memory-mysql', redirect: '/class6' },
  { path: '/tools', redirect: '/class7' },
  { path: '/mcp', redirect: '/class8' },
  { path: '/vector', redirect: '/class9' },
  { path: '/skill', redirect: '/class10' },
  { path: '/milvus', redirect: '/class11' },
  { path: '/decision', redirect: '/class12' },
  { path: '/simple-rag', redirect: '/class13' },
  { path: '/compliance', redirect: '/class14' },
  { path: '/multimodal', redirect: '/class15' },
  { path: '/evaluation', redirect: '/class16' },
  { path: '/sanbox', redirect: '/class17' },
  { path: '/es-rag', redirect: '/class18' },
  { path: '/nl2sql', redirect: '/class20' },
  { path: '/observability', redirect: '/class21' },

  { path: '/:pathMatch(.*)*', redirect: '/class1' }
]

export default createRouter({
  history: createWebHistory(),
  routes
})
