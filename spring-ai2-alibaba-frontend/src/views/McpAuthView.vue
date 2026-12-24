<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ErrorTip from '../components/ErrorTip.vue'
import ApiModeTabs from '../components/ApiModeTabs.vue'
import type { ApiMode } from '../components/apiMode'
import { api } from '../api/courses'

const modes: ApiMode[] = [
  { key: 'header', label: 'POST /auth/chat · token-1', name: '自定义 Header', desc: '请求头携带 token-1: yingzi-1' },
  { key: 'apikey', label: 'POST /auth/chat · X-API-Key', name: 'API Key', desc: '请求头携带 X-API-Key: mycustomapikey' },
  { key: 'oauth2', label: 'POST /auth/chat · Bearer Token', name: 'OAuth2', desc: 'client_credentials 获取令牌后携带 Authorization: Bearer' }
]

const mode = ref('header')
const authorized = ref(true)
const question = ref('北京现在几点？')
const loading = ref(false)
const error = ref('')
const messages = ref<Message[]>([])
const tools = ref<string[]>([])
const toolsLoading = ref(false)

const presets = [
  '北京现在几点？（服务端 getCityTimeMethod）',
  '上海天气怎么样？（服务端 getSecureWeather）',
  '查询客户端本地信息（客户端 getLocalClientInfo）'
]

/** 当前模式与权限状态实际会写入请求头的值，方便页面直接观察差异 */
const credentialHint = computed(() => {
  if (mode.value === 'header') {
    return authorized.value ? 'token-1: yingzi-1（有权限）' : 'token-1: invalid-token（无权限）'
  }
  if (mode.value === 'apikey') {
    return authorized.value ? 'X-API-Key: mycustomapikey（有权限）' : 'X-API-Key: invalid-apikey（无权限）'
  }
  return authorized.value
    ? 'Authorization: Bearer <有效令牌>（有权限）'
    : 'Authorization: Bearer invalid-token（无权限）'
})

async function loadTools() {
  toolsLoading.value = true
  error.value = ''
  try {
    const res = await api.mcpAuth.get('/auth/tools', {
      params: { mode: mode.value, authorized: authorized.value }
    })
    tools.value = res.data || []
  } catch (e: any) {
    tools.value = []
    error.value = e.message
  } finally {
    toolsLoading.value = false
  }
}

function onModeChange(value: string) {
  mode.value = value
  messages.value = []
  loadTools()
}

function onAuthorizedChange(value: boolean) {
  authorized.value = value
  messages.value = []
  loadTools()
}

async function send() {
  if (loading.value || !question.value.trim()) return
  error.value = ''
  loading.value = true
  const text = question.value.trim()
  const stateLabel = authorized.value ? '有权限' : '无权限'
  messages.value.push({ role: 'user', content: `[${mode.value} · ${stateLabel}] ${text}` })
  try {
    const res = await api.mcpAuth.post('/auth/chat', {
      mode: mode.value,
      question: text,
      authorized: authorized.value
    })
    messages.value.push({ role: 'assistant', content: res.data.answer || '（空响应）' })
  } catch (e: any) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(loadTools)
</script>

<template>
  <div class="view mcp-auth">
    <p class="tip">
      Server 端（8105）在一个 /mcp 端点统一支持自定义 Header / API Key / OAuth2；
      Client 端（8104）按模式选择对应的 MCP 连接并交给 DashScope 大模型调用工具。
      客户端本地工具 getLocalClientInfo 不经过 MCP Server，可通过下方预制提问与服务端工具区分。
    </p>

    <ApiModeTabs :model-value="mode" :modes="modes" @update:model-value="onModeChange" />

    <div class="mode-row auth-switch">
      <span class="api-mode-label">权限</span>
      <button
        type="button"
        class="tab"
        :class="{ active: authorized }"
        @click="onAuthorizedChange(true)"
      >有权限</button>
      <button
        type="button"
        class="tab"
        :class="{ active: !authorized }"
        @click="onAuthorizedChange(false)"
      >无权限</button>
      <span class="credential-hint">请求头：{{ credentialHint }}</span>
    </div>

    <section class="tools">
      <div class="tools-title">当前模式暴露的 MCP 工具（GET /auth/tools?mode={{ mode }}&authorized={{ authorized }}）</div>
      <div v-if="toolsLoading" class="muted">加载中...</div>
      <ul v-else-if="tools.length">
        <li v-for="item in tools" :key="item">{{ item }}</li>
      </ul>
      <div v-else class="muted">{{ authorized ? '暂无工具（请确认 auth-server 已启动在 8105 端口）' : '无权限，无法获取工具列表' }}</div>
      <div class="local-tool">客户端本地工具：getLocalClientInfo（不经过 MCP Server）</div>
    </section>

    <ErrorTip v-if="error" :message="error" />

    <div class="chat-card">
      <MessageList v-if="messages.length" :messages="messages" />
      <div v-else class="empty">选择鉴权模式和权限状态后发送问题，观察模型在“有权限”和“无权限”下能否成功调用 MCP 工具。</div>
      <ChatPanel
        v-model="question"
        :loading="loading"
        :preset-questions="presets"
        endpoint-label="POST /auth/chat"
        @send="send"
      />
    </div>
  </div>
</template>

<style scoped>
.mcp-auth { max-width: 1100px; }
.auth-switch { margin: 4px 0 14px; }
.credential-hint { font-size: 12px; color: #64748b; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.tools { margin: 14px 0; padding: 12px 14px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; }
.tools-title { font-size: 12px; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; color: #475569; margin-bottom: 6px; }
.tools ul { margin: 0; padding-left: 18px; font-size: 13px; color: #334155; line-height: 1.8; }
.muted { font-size: 13px; color: #94a3b8; }
.local-tool { margin-top: 8px; padding-top: 8px; border-top: 1px dashed #e2e8f0; font-size: 12px; color: #64748b; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.empty { padding: 18px; color: #94a3b8; font-size: 13px; text-align: center; }
.chat-card { background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 14px; }
</style>
