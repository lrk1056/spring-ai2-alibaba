<script setup lang="ts">
import { ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet } from '../api/request'

const question = ref('用一句话介绍 Spring AI Alibaba')
const messages = ref<Message[]>([])
const loading = ref(false)
const streaming = ref(false)
const error = ref('')
let controller: AbortController | null = null

const presets = ['用一句话介绍 Spring AI Alibaba', 'Spring AI 的 Advisor 有什么用？', '写一句诗']
const modes = ['stream', 'sync'] as const
const mode = ref<(typeof modes)[number]>('stream')

async function send() {
  if (!question.value || loading.value) return
  error.value = ''
  const q = question.value
  messages.value.push({ role: 'user', content: q })
  const assistant: Message = { role: 'assistant', content: '' }
  messages.value.push(assistant)
  loading.value = true
  try {
    if (mode.value === 'stream') {
      streaming.value = true
      controller = new AbortController()
      await streamGet(streamUrls.chat, { question: q }, chunk => {
        assistant.content += chunk
      }, controller.signal)
    } else {
      const res = await api.chat.get('/chat/sync', { params: { question: q } })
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

function stop() {
  controller?.abort()
}
</script>

<template>
  <div class="view">
    <p class="tip">课程1 演示同步与 Flux 流式聊天。流式模式按 SSE 逐字渲染，可随时停止。</p>
    <div class="mode-row">
      <span>模式：</span>
      <button v-for="m in modes" :key="m" class="tab" :class="{ active: mode === m }" @click="mode = m">
        {{ m === 'stream' ? '流式输出' : '同步输出' }}
      </button>
    </div>
    <MessageList :messages="messages" :streaming="streaming" />
    <ChatPanel v-model="question" :loading="loading" :preset-questions="presets" @send="send" @stop="stop" />
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
