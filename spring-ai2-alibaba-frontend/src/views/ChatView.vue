<script setup lang="ts">
import { computed, ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet, streamSse } from '../api/request'
import type { ChatTrace, RawChatResponse } from '../api/types'

const question = ref('用一句话介绍 Spring AI Alibaba')
const messages = ref<Message[]>([])
const loading = ref(false)
const streaming = ref(false)
const error = ref('')
let controller: AbortController | null = null

const presets = ['用一句话介绍 Spring AI Alibaba', 'Spring AI 的 Advisor 有什么用？', '写一句诗']

type ModeKey = 'sync' | 'stream' | 'stream-response' | 'raw' | 'advisor' | 'trace' | 'trace-stream'

interface ModeOption {
  key: ModeKey
  label: string
  hint: string
}

/** 与 ChatController 的 7 个 @GetMapping 一一对应 */
const modes: ModeOption[] = [
  { key: 'sync', label: '同步 /chat/sync', hint: 'call() 阻塞到完整回答，返回纯文本。' },
  { key: 'stream', label: '流式 /chat/stream', hint: 'Flux<String> 逐片推送，页面即时追加。' },
  {
    key: 'stream-response',
    label: '流式响应 /chat/stream-response',
    hint: 'stream().chatResponse() 读取带元数据的分片，再提取文本。'
  },
  {
    key: 'raw',
    label: '原始 ChatResponse /chat/stream-chat-response',
    hint: '后端直接返回 Flux<ChatResponse>，前端逐片解析文本与元数据；ChatResponse 不含请求对象，请求侧展示实际发送的问题。'
  },
  {
    key: 'advisor',
    label: 'Advisor /chat/advisor',
    hint: '经过 MyTimingAdvisor 与 SimpleLoggerAdvisor，耗时日志输出到后端控制台。'
  },
  {
    key: 'trace',
    label: '同步 Trace /chat/trace',
    hint: '一次调用同时返回完整回答与请求 / 响应 JSON 快照。'
  },
  {
    key: 'trace-stream',
    label: '流式 Trace /chat/trace/stream',
    hint: 'SSE 先发 event: chunk 分片，结束时补 event: trace 完整报文。'
  }
]
const mode = ref<ModeKey>('trace-stream')
const currentMode = computed(() => modes.find(m => m.key === mode.value) ?? modes[0])

async function send() {
  if (!question.value || loading.value) return
  error.value = ''
  const q = question.value
  messages.value.push({ role: 'user', content: q })
  messages.value.push({ role: 'assistant', content: '' })
  // 必须持有数组内的响应式代理：push 的原始对象在 Vue 3 中不是代理，
  // 直接改它不会触发重渲染，会导致流式内容在结束时才一次性出现。
  const assistant = messages.value[messages.value.length - 1]
  loading.value = true
  try {
    if (mode.value === 'sync' || mode.value === 'advisor') {
      const path = mode.value === 'advisor' ? '/chat/advisor' : '/chat/sync'
      const res = await api.chat.get<string>(path, { params: { question: q } })
      assistant.content = res.data
    } else if (mode.value === 'stream' || mode.value === 'stream-response') {
      streaming.value = true
      controller = new AbortController()
      const url = mode.value === 'stream' ? streamUrls.chat : streamUrls.chatStreamResponse
      await streamGet(
        url,
        { question: q },
        chunk => {
          assistant.content += chunk
        },
        controller.signal
      )
    } else if (mode.value === 'raw') {
      streaming.value = true
      controller = new AbortController()
      const chunks: RawChatResponse[] = []
      await streamSse(
        streamUrls.chatRaw,
        { question: q },
        {
          onChunk: data => {
            if (!data || data === '[DONE]') return
            const chunk = JSON.parse(data) as RawChatResponse
            chunks.push(chunk)
            assistant.content += rawText(chunk)
          }
        },
        controller.signal
      )
      // ChatResponse 本身没有请求字段，请求侧由发起方按实际发送内容还原
      assistant.raw = {
        request: { stream: true, messages: [{ role: 'user', content: q }] },
        content: assistant.content,
        chunks
      }
    } else if (mode.value === 'trace') {
      // 同步接口直接返回完整回答 + 报文快照，避免为了看 JSON 再发一次模型请求
      const res = await api.chat.get<ChatTrace>('/chat/trace', { params: { question: q } })
      assistant.content = res.data.response.content
      assistant.trace = res.data
    } else {
      streaming.value = true
      controller = new AbortController()
      // 用带命名事件的接口：chunk 仍是正文分片，结束后额外收到一条 trace（完整请求 / 响应 JSON）
      let trace: ChatTrace | null = null
      await streamSse(
        streamUrls.chatTraceStream,
        { question: q },
        {
          onChunk: chunk => {
            assistant.content += chunk
          },
          onEvent: (event, data) => {
            if (event === 'trace') trace = JSON.parse(data) as ChatTrace
          }
        },
        controller.signal
      )
      assistant.trace = trace
    }
  } catch (e) {
    if ((e as Error).name === 'AbortError') {
      if (!assistant.content) assistant.content = '（已停止）'
    } else {
      error.value = (e as Error).message
      if (!assistant.content) assistant.content = '（请求失败）'
    }
  } finally {
    loading.value = false
    streaming.value = false
    controller = null
  }
}

function stop() {
  controller?.abort()
}

/** 从原始 ChatResponse JSON 中取增量文本；result 与 results 都兼容 */
function rawText(chunk: RawChatResponse): string {
  return chunk.result?.output?.text ?? chunk.results?.[0]?.output?.text ?? ''
}
</script>

<template>
  <div class="view">
    <p class="tip">
      课程1 覆盖 ChatController 的全部 7 个接口：同步、Flux 流式、chatResponse 流式、原始 ChatResponse 流、自定义
      Advisor、同步 Trace、流式 Trace。流式接口按 SSE 逐字渲染，可随时停止；Trace 与原始 ChatResponse 模式会额外展示请求
      / 响应 JSON。
    </p>
    <div class="mode-row">
      <span>接口：</span>
      <button
        v-for="m in modes"
        :key="m.key"
        class="tab"
        :class="{ active: mode === m.key }"
        @click="mode = m.key"
      >
        {{ m.label }}
      </button>
    </div>
    <p class="mode-hint">{{ currentMode.hint }}</p>
    <MessageList :messages="messages" :streaming="streaming" />
    <ChatPanel v-model="question" :loading="loading" :preset-questions="presets" @send="send" @stop="stop" />
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
