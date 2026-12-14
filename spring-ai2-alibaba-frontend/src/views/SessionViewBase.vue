<script setup lang="ts">
import { ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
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
let controller: AbortController | null = null

async function send(stream: boolean) {
  if (!question.value || loading.value) return
  error.value = ''
  const q = question.value
  messages.value.push({ role: 'user', content: q })
  const assistant: Message = { role: 'assistant', content: '' }
  messages.value.push(assistant)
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
    <p class="tip">{{ title }}：同一 sessionId 连续对话有记忆，换 id 即隔离。支持流式/同步、查历史、清空、按用户列会话。</p>
    <SessionBar v-model:session-id="sessionId" v-model:user-id="userId" />
    <MessageList :messages="messages" :streaming="streaming" />
    <ChatPanel v-model="question" :loading="loading" :preset-questions="['我叫张三，请记住', '我叫什么名字？']" @send="send(true)" @stop="stop" />
    <div class="btn-row">
      <button class="btn" :disabled="loading" @click="send(false)">同步发送</button>
      <button class="btn" :disabled="loading" @click="history">查历史</button>
      <button class="btn" :disabled="loading" @click="listSessions">列用户会话</button>
      <button class="btn danger" :disabled="loading" @click="clear">清空会话</button>
    </div>
    <div class="panels">
      <div><h4>历史消息</h4><ResultTable :rows="historyRows" /></div>
      <div><h4>用户会话</h4><ResultTable :rows="sessionRows" /></div>
    </div>
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
