<script setup lang="ts">
import { ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api } from '../api/courses'

const question = ref('介绍一下你自己')
const voice = ref('幽默')
const messages = ref<Message[]>([])
const loading = ref(false)
const error = ref('')

async function call(path: string, params: Record<string, string>) {
  error.value = ''
  loading.value = true
  messages.value.push({ role: 'user', content: `[${params.voice || '对比'}] ${question.value}` })
  try {
    const res = await api.prompt.get(path, { params })
    messages.value.push({ role: 'assistant', content: typeof res.data === 'string' ? res.data : JSON.stringify(res.data) })
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

function send() { call('/prompt/system', { question: question.value, voice: voice.value }) }
function compare() { call('/prompt/compare', { question: question.value }) }
function template() { call('/prompt/template', { topic: question.value }) }
</script>

<template>
  <div class="view">
    <p class="tip">课程2 演示系统/用户提示词与模板。切换 voice 观察同一问题的不同回答风格。</p>
    <div class="inline-row">
      <label>风格 voice：
        <select v-model="voice">
          <option>幽默</option><option>严肃</option><option>简洁</option><option>莎士比亚</option>
        </select>
      </label>
    </div>
    <MessageList :messages="messages" />
    <ChatPanel v-model="question" :loading="loading" @send="send" />
    <div class="btn-row">
      <button class="btn" :disabled="loading" @click="compare">风格对比</button>
      <button class="btn" :disabled="loading" @click="template">模板接口（topic=问题）</button>
    </div>
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
