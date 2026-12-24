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

  // 兼容旧地址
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
