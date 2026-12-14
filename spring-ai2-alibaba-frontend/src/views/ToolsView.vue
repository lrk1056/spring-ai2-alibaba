<script setup lang="ts">
import { ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ApiModeTabs from '../components/ApiModeTabs.vue'
import type { ApiMode } from '../components/apiMode'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet } from '../api/request'

const question = ref('查订单 SO001')
const messages = ref<Message[]>([])
const loading = ref(false)
const error = ref('')
const mode = ref('orderStream')

type ToolMode = ApiMode & { path: string; stream?: boolean; url?: string; preset: string }

const modes: ToolMode[] = [
  { key: 'weather', label: 'GET /tools/weather', desc: '天气工具；同步返回完整文本。', path: '/tools/weather', preset: '北京天气怎么样' },
  { key: 'weatherStream', label: 'GET /tools/weather/stream', desc: '天气工具；Flux 流式返回。', path: '/tools/weather/stream', stream: true, url: streamUrls.toolsWeather, preset: '北京天气怎么样' },
  { key: 'date', label: 'GET /tools/date', desc: '日期工具；同步返回完整文本。', path: '/tools/date', preset: '今天几号' },
  { key: 'dateStream', label: 'GET /tools/date/stream', desc: '日期工具；Flux 流式返回。', path: '/tools/date/stream', stream: true, url: streamUrls.toolsDate, preset: '今天几号' },
  { key: 'order', label: 'GET /tools/order', desc: '订单工具（真实查 MySQL）；同步返回完整文本。', path: '/tools/order', preset: '查订单 SO001' },
  { key: 'orderStream', label: 'GET /tools/order/stream', desc: '订单工具（真实查 MySQL）；Flux 流式返回，主演示入口。', path: '/tools/order/stream', stream: true, url: streamUrls.toolsOrder, preset: '查订单 SO001' }
]

const current = () => modes.find((item) => item.key === mode.value)!

function pick(key: string) {
  mode.value = key
  question.value = current().preset
}

async function send() {
  if (!question.value || loading.value) return
  const selected = current()
  error.value = ''
  loading.value = true
  messages.value.push({ role: 'user', content: `[${selected.label}] ${question.value}` })
  try {
    if (selected.stream) {
      messages.value.push({ role: 'assistant', content: '' })
      const target = messages.value[messages.value.length - 1]
      await streamGet(selected.url!, { question: question.value }, (chunk) => {
        target.content += chunk
      })
    } else {
      const res = await api.tools.get(selected.path, { params: { question: question.value } })
      messages.value.push({ role: 'assistant', content: typeof res.data === 'string' ? res.data : JSON.stringify(res.data) })
    }
  } catch (e) {
    error.value = (e as Error).message
    messages.value.push({ role: 'assistant', content: '（请求失败，请确认已启动课程7工程与 MySQL）' })
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="view">
    <p class="tip">课程7 演示模型自动选择工具：天气 / 日期 / 订单（真实查库）。订单主演示入口为 <code>/tools/order/stream</code>。</p>
    <ApiModeTabs :model-value="mode" :modes="modes" @update:model-value="pick" />
    <MessageList :messages="messages" />
    <ChatPanel v-model="question" :loading="loading" @send="send" />
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
