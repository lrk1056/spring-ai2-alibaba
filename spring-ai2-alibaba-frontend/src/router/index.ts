import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/', redirect: '/chat' },
  { path: '/chat', name: 'chat', component: () => import('../views/ChatView.vue'), meta: { title: '课程1 · 基础聊天' } },
  { path: '/prompt', name: 'prompt', component: () => import('../views/PromptView.vue'), meta: { title: '课程2 · 提示词与模板' } },
  { path: '/structured', name: 'structured', component: () => import('../views/StructuredView.vue'), meta: { title: '课程3 · 结构化输出' } },
  { path: '/memory', name: 'memory', component: () => import('../views/MemoryView.vue'), meta: { title: '课程4 · 内存会话' } },
  { path: '/memory-redis', name: 'memoryRedis', component: () => import('../views/MemoryRedisView.vue'), meta: { title: '课程5 · Redis 会话' } },
  { path: '/memory-mysql', name: 'memoryMysql', component: () => import('../views/MemoryMysqlView.vue'), meta: { title: '课程6 · MySQL 会话' } },
  { path: '/tools', name: 'tools', component: () => import('../views/ToolsView.vue'), meta: { title: '课程7 · 工具调用' } },
  { path: '/mcp', name: 'mcp', component: () => import('../views/McpView.vue'), meta: { title: '课程8 · MCP' } },
  { path: '/vector', name: 'vector', component: () => import('../views/VectorView.vue'), meta: { title: '课程9 · 向量检索' } }
]

export default createRouter({
  history: createWebHistory(),
  routes
})
