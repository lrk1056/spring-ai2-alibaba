<script setup lang="ts">
import { computed, ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ApiModeTabs from '../components/ApiModeTabs.vue'
import type { ApiMode } from '../components/apiMode'
import SessionBar from '../components/SessionBar.vue'
import ResultTable from '../components/ResultTable.vue'
import ErrorTip from '../components/ErrorTip.vue'
import type { AxiosInstance } from 'axios'
import { streamGet } from '../api/request'

const props = defineProps<{
  title: string
  api: AxiosInstance
  streamUrl: string
  prefix: string
  syncEnabled?: boolean
}>()

const sessionId = ref('demo-001')
const userId = ref('user-1')
const question = ref('我叫张三，请记住')
const messages = ref<Message[]>([])
const historyRows = ref<Record<string, unknown>[]>([])
const sessionRows = ref<Record<string, unknown>[]>([])
const loading = ref(false)
const streaming = ref(false)
const error = ref('')
const chatMode = ref('stream')
let controller: AbortController | null = null

const chatModes = computed<ApiMode[]>(() => [
  ...(props.syncEnabled === false ? [] : [{ key: 'sync', label: `GET ${props.prefix}/chat`, desc: '同步返回完整回答；适合观察一次性的 JSON/字符串结果。' }]),
  { key: 'stream', label: `GET ${props.prefix}/chat/stream`, desc: 'Flux 流式返回文本分片；页面默认使用该模式。' }
])

async function send(stream: boolean) {
  if (!question.value || loading.value) return
  error.value = ''
  const q = question.value
  messages.value.push({ role: 'user', content: q })
  messages.value.push({ role: 'assistant', content: '' })
  // 必须通过数组内的响应式代理写入，直接改原始对象不会触发重渲染
  const assistant = messages.value[messages.value.length - 1]
  loading.value = true
  const params = { sessionId: sessionId.value, userId: userId.value, question: q }
  try {
    if (stream) {
      streaming.value = true
      controller = new AbortController()
      await streamGet(props.streamUrl, params, c => { assistant.content += c }, controller.signal)
    } else {
      const res = await props.api.get(`${props.prefix}/chat`, { params })
      assistant.content = typeof res.data === 'string' ? res.data : JSON.stringify(res.data)
    }
  } catch (e) {
    error.value = (e as Error).message
    if (!assistant.content) assistant.content = '（请求失败）'
  } finally {
    loading.value = false
    streaming.value = false
    controller = null
  }
}

async function history() {
  error.value = ''
  try {
    const res = await props.api.get(`${props.prefix}/history`, { params: { sessionId: sessionId.value } })
    const data = Array.isArray(res.data) ? res.data : [res.data]
    historyRows.value = data.map((x: unknown) => ({ 内容: typeof x === 'string' ? x : JSON.stringify(x) }))
  } catch (e) { error.value = (e as Error).message }
}

async function listSessions() {
  error.value = ''
  try {
    const res = await props.api.get(`${props.prefix}/sessions`, { params: { userId: userId.value } })
    const data = Array.isArray(res.data) ? res.data : [res.data]
    sessionRows.value = data.map((x: unknown) => ({ 会话: typeof x === 'string' ? x : JSON.stringify(x) }))
  } catch (e) { error.value = (e as Error).message }
}

async function clear() {
  if (!confirm(`确定清空会话 ${sessionId.value} 吗？`)) return
  error.value = ''
  try {
    await props.api.delete(`${props.prefix}/clear`, { params: { sessionId: sessionId.value } })
    messages.value = []
    historyRows.value = []
  } catch (e) { error.value = (e as Error).message }
}

function stop() { controller?.abort() }
</script>

<template>
  <div class="view">
    <p class="tip">{{ title }}：同一 sessionId 连续对话有记忆，换 id 即隔离。{{ syncEnabled === false ? '该课程只提供流式聊天接口，另可查历史、清空、按用户列会话。' : '支持流式/同步、查历史、清空、按用户列会话。' }}</p>
    <SessionBar v-model:session-id="sessionId" v-model:user-id="userId" />
    <ApiModeTabs v-model="chatMode" :modes="chatModes" />
    <MessageList :messages="messages" :streaming="streaming" />
    <ChatPanel v-model="question" :loading="loading" :preset-questions="['我叫张三，请记住', '我叫什么名字？']" @send="send(chatMode === 'stream')" @stop="stop" />
    <div class="btn-row">
      <button v-if="syncEnabled !== false" class="btn" :disabled="loading" @click="send(false)">同步发送</button>
      <button class="btn" :disabled="loading" @click="history">GET {{ prefix }}/history</button>
      <button class="btn" :disabled="loading" @click="listSessions">GET {{ prefix }}/sessions</button>
      <button class="btn danger" :disabled="loading" @click="clear">DELETE {{ prefix }}/clear</button>
    </div>
    <p class="mode-hint">查历史：按 sessionId 读取消息；列用户会话：按 userId 列出会话；清空会话：删除该 sessionId 的记忆。</p>
    <div class="panels">
      <div><h4>历史消息</h4><ResultTable :rows="historyRows" /></div>
      <div><h4>用户会话</h4><ResultTable :rows="sessionRows" /></div>
    </div>
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
