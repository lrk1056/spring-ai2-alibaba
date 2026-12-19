<script setup lang="ts">
import { ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ApiModeTabs from '../components/ApiModeTabs.vue'
import type { ApiMode } from '../components/apiMode'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet } from '../api/request'

const question = ref('介绍一下你自己')
const voice = ref('幽默')
const messages = ref<Message[]>([])
const loading = ref(false)
const error = ref('')
const mode = ref('systemStream')

type PromptMode = ApiMode & {
  path: string
  stream?: boolean
  url?: string
  params: (q: string) => Record<string, string>
}

const modes: PromptMode[] = [
  { key: 'system', name: '系统提示词（同步）', label: 'GET /prompt/system', desc: '请求级 system 提示词；同步返回完整字符串。', path: '/prompt/system', params: (q) => ({ question: q, voice: voice.value }) },
  { key: 'systemStream', name: '系统提示词（流式）', label: 'GET /prompt/system/stream', desc: '请求级 system 提示词；Flux 流式返回文本分片。', path: '/prompt/system/stream', stream: true, url: streamUrls.promptSystem, params: (q) => ({ question: q, voice: voice.value }) },
  { key: 'user', name: '用户提示词（同步）', label: 'GET /prompt/user', desc: '只有 user 提示词，不设置 system；同步返回。', path: '/prompt/user', params: (q) => ({ question: q }) },
  { key: 'userStream', name: '用户提示词（流式）', label: 'GET /prompt/user/stream', desc: '只有 user 提示词；Flux 流式返回。', path: '/prompt/user/stream', stream: true, url: streamUrls.promptUser, params: (q) => ({ question: q }) },
  { key: 'template', name: '模板渲染（同步）', label: 'GET /prompt/template', desc: '读取 classpath 模板并渲染 topic；同步返回。', path: '/prompt/template', params: (q) => ({ topic: q }) },
  { key: 'templateStream', name: '模板渲染（流式）', label: 'GET /prompt/template/stream', desc: '模板渲染后以 Flux 流式返回。', path: '/prompt/template/stream', stream: true, url: streamUrls.promptTemplate, params: (q) => ({ topic: q }) },
  { key: 'compare', name: '提示词对比（同步）', label: 'GET /prompt/compare', desc: '同一问题分别用简洁/啰嗦 system 提示词；返回两个结果的 JSON。', path: '/prompt/compare', params: (q) => ({ question: q }) },
  { key: 'compareStream', name: '提示词对比（流式）', label: 'GET /prompt/compare/stream', desc: '依次流式输出简洁版与啰嗦版，两段之间用标题分隔。', path: '/prompt/compare/stream', stream: true, url: streamUrls.promptCompare, params: (q) => ({ question: q }) }
]

const current = () => modes.find((item) => item.key === mode.value)!

async function send() {
  const selected = current()
  error.value = ''
  loading.value = true
  messages.value.push({ role: 'user', content: `[${selected.label}] ${question.value}` })
  try {
    if (selected.stream) {
      messages.value.push({ role: 'assistant', content: '' })
      const target = messages.value[messages.value.length - 1]
      await streamGet(selected.url!, selected.params(question.value), (chunk) => {
        target.content += chunk
      })
    } else {
      const res = await api.prompt.get(selected.path, { params: selected.params(question.value) })
      messages.value.push({ role: 'assistant', content: typeof res.data === 'string' ? res.data : JSON.stringify(res.data, null, 2) })
    }
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="view">
    <p class="tip">课程2 演示系统/用户提示词与模板。切换接口可对照同步与 Flux 流式结果；voice 只影响 system 接口。</p>
    <ApiModeTabs v-model="mode" :modes="modes" />
    <div class="inline-row">
      <label>风格 voice：
        <select v-model="voice">
          <option>幽默</option><option>严肃</option><option>简洁</option><option>莎士比亚</option>
        </select>
      </label>
    </div>
    <MessageList :messages="messages" />
    <ChatPanel v-model="question" :loading="loading" @send="send" />
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
