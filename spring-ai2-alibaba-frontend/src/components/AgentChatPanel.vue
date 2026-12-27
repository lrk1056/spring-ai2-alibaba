<script setup lang="ts">
import { computed, ref } from 'vue'
import EndpointTag from './EndpointTag.vue'

/**
 * 通用 Agent 对话面板（课程23~26、28、30 共用）。
 * 请求：POST `${base}${chatPath}`  body: { message, threadId }
 * 响应：{ response, threadId, success, error? }
 */
const props = defineProps<{
  base: string
  chatPath: string
  port?: string
  placeholder?: string
  examples?: string[]
  intro?: string
}>()

interface ChatItem {
  role: 'user' | 'assistant'
  text: string
}

const messages = ref<ChatItem[]>([])
const input = ref('')
const loading = ref(false)
const threadId = ref(crypto.randomUUID())
const showRequest = ref(false)
const lastRequest = ref('')

const proxyPath = computed(() => `${props.base}${props.chatPath}`)
const requestSample = computed(() =>
  `POST ${proxyPath.value}\nContent-Type: application/json\n\n{\n  "message": "把 Hello ReactAgent 写入 demo.txt，再读出来确认一下",\n  "threadId": "会话ID（多轮记忆用，可留空自动生成）"\n}`)

async function send(text?: string) {
  const question = (text ?? input.value).trim()
  if (!question || loading.value) return
  messages.value.push({ role: 'user', text: question })
  input.value = ''
  loading.value = true
  const pendingIndex = messages.value.push({ role: 'assistant', text: '思考中…' }) - 1
  try {
    const body = { message: question, threadId: threadId.value }
    lastRequest.value = JSON.stringify(body, null, 2)
    const res = await fetch(proxyPath.value, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data = await res.json()
    if (data.threadId) threadId.value = data.threadId
    const answer = data.response ?? data.message ?? JSON.stringify(data)
    messages.value[pendingIndex].text = data.success === false
      ? `❌ ${data.error || answer || '请求失败'}`
      : String(answer)
  } catch (e) {
    messages.value[pendingIndex].text = `❌ 请求失败：${(e as Error).message}`
  } finally {
    loading.value = false
  }
}

function reset() {
  messages.value = []
  threadId.value = crypto.randomUUID()
  lastRequest.value = ''
}

defineExpose({ send })
</script>

<template>
  <div class="agent-card chat-card">
    <div class="agent-card-head">
      <div class="agent-card-title">
        对话调试
        <span class="agent-card-sub">请求体：{ message, threadId }</span>
      </div>
      <EndpointTag method="POST" :path="chatPath" :port="port" :proxy="proxyPath" desc="发送问题，返回最终回答" />
    </div>

    <p v-if="intro" class="chat-intro">{{ intro }}</p>

    <div v-if="examples?.length" class="presets">
      <span class="presets-label">示例：</span>
      <button v-for="ex in examples" :key="ex" class="preset" :disabled="loading" @click="send(ex)">
        {{ ex }}
      </button>
    </div>

    <div class="message-list">
      <div v-if="!messages.length" class="empty">输入问题开始对话</div>
      <div v-for="(m, i) in messages" :key="i" class="message" :class="m.role">
        <span class="role">{{ m.role === 'user' ? '我' : 'AI' }}</span>
        <div class="content">
          <div class="bubble">{{ m.text }}</div>
        </div>
      </div>
    </div>

    <div class="input-row chat-input-row">
      <textarea
        v-model="input"
        :placeholder="placeholder || '输入问题，Ctrl+Enter 发送'"
        rows="2"
        @keydown.ctrl.enter="send()"
        @keydown.meta.enter="send()"
      ></textarea>
      <div class="actions">
        <div class="btn-with-ep">
          <button class="btn primary" :disabled="loading || !input.trim()" :title="`POST ${proxyPath}`" @click="send()">
            {{ loading ? '请求中…' : '发送' }}
          </button>
          <span class="btn-ep">POST {{ chatPath }}</span>
        </div>
        <div class="btn-with-ep">
          <button class="btn" :disabled="loading" @click="reset">清空</button>
          <span class="btn-ep">仅清空页面会话</span>
        </div>
      </div>
    </div>

    <details class="request-details">
      <summary>查看本页请求示例（与后端接口 {{ chatPath }} 一一对应）</summary>
      <pre class="trace-json">{{ lastRequest ? `最近一次请求：\n${lastRequest}\n\n接口模板：\n${requestSample}` : requestSample }}</pre>
    </details>
  </div>
</template>

<style scoped>
.chat-card { margin-bottom: 0; }
.chat-intro { margin: 0 0 10px; color: #6b7280; font-size: 12px; line-height: 1.7; }
.presets { align-items: center; }
.presets-label { font-size: 12px; color: #6b7280; }
.preset:disabled { opacity: .5; cursor: not-allowed; }
.chat-input-row { margin-top: 12px; align-items: flex-end; }
.chat-input-row textarea { min-height: 44px; resize: vertical; }
.chat-input-row .actions { align-items: flex-start; }
.chat-input-row .btn-ep { white-space: nowrap; }
</style>
