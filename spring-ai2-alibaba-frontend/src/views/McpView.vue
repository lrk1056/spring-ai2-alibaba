<script setup lang="ts">
import { ref, onMounted } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api } from '../api/courses'

const question = ref('北京天气怎么样')
const messages = ref<Message[]>([])
const loading = ref(false)
const error = ref('')
const status = ref('检查中...')
const modes = [
  { key: 'chat', label: '自动(含降级)', base: 'mcpClient', path: '/client/chat' },
  { key: 'chat/mcp-only', label: '强制 MCP', base: 'mcpClient', path: '/client/chat/mcp-only' },
  { key: 'local', label: '本地工具', base: 'mcpInvoke', path: '/mcp/local' }
] as const
const active = ref<(typeof modes)[number]['key']>('chat')

async function refreshStatus() {
  try {
    const res = await api.mcpClient.get('/client/status')
    status.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data)
  } catch (e) {
    status.value = `Client 未启动（${(e as Error).message}）`
  }
}
onMounted(refreshStatus)

async function send() {
  if (!question.value || loading.value) return
  error.value = ''
  loading.value = true
  const mode = modes.find(m => m.key === active.value)!
  messages.value.push({ role: 'user', content: `[${mode.label}] ${question.value}` })
  try {
    const instance = api[mode.base]
    const res = await instance.get(mode.path, { params: { question: question.value } })
    messages.value.push({ role: 'assistant', content: typeof res.data === 'string' ? res.data : JSON.stringify(res.data) })
  } catch (e) {
    error.value = (e as Error).message
    messages.value.push({ role: 'assistant', content: '（请求失败，请确认对应工程已启动）' })
  } finally {
    loading.value = false
    refreshStatus()
  }
}
</script>

<template>
  <div class="view">
    <p class="tip">课程8 演示本地工具、外部 MCP 调用与 Server 未启动时的降级。先单独启动 Client 观察本地降级，再启动 Server 观察切换。</p>
    <div class="status-box">MCP 状态：<code>{{ status }}</code> <button class="btn small" @click="refreshStatus">刷新</button></div>
    <div class="mode-row">
      <button v-for="m in modes" :key="m.key" class="tab" :class="{ active: active === m.key }" @click="active = m.key">{{ m.label }}</button>
    </div>
    <MessageList :messages="messages" />
    <ChatPanel v-model="question" :loading="loading" @send="send" />
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
