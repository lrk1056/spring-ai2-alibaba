<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue'
import { api, streamUrls } from '../api/courses'

/**
 * 课程21 · 可观测性
 *
 * 前端与后端的交互约定：
 * 1. 流式接口（/observability/chat/stream、/observability/tools/stream）：SSE 逐段输出文本，
 *    响应头 X-Trace-Id 带回服务端当前链路 ID，页面据此拼接 Zipkin 链接；
 * 2. 同步接口（embedding / image / custom chat）：返回 JSON，内含 traceId 与耗时；
 * 3. 自定义 ObservationHandler 事件：GET /observability/observation/events 轮询展示 START/STOP/ERROR。
 */

type TabKey = 'chat' | 'tools' | 'handler' | 'model'

interface ObservationEvent {
  id: number
  traceId: string
  operationName: string | null
  contextualName: string | null
  phase: '开始' | '结束' | '异常'
  timestamp: number
  durationMs: number | null
  detail: string
}

const tabs: { key: TabKey; label: string; endpoint: string }[] = [
  { key: 'chat', label: '对话链路', endpoint: 'GET /observability/chat/stream' },
  { key: 'tools', label: '工具调用', endpoint: 'GET /observability/tools/stream' },
  { key: 'handler', label: '自定义 Handler', endpoint: 'GET /custom/observation/chat' },
  { key: 'model', label: '向量与图片', endpoint: 'GET /observability/embedding · /image/generate' }
]

const activeTab = ref<TabKey>('chat')
const health = ref<'checking' | 'up' | 'down'>('checking')
const errorMessage = ref('')

function zipkinUrl(traceId: string) {
  return traceId ? `http://localhost:9411/zipkin/traces/${traceId}` : ''
}

async function checkHealth() {
  health.value = 'checking'
  try {
    await api.observability.get('/actuator/health')
    health.value = 'up'
  } catch {
    health.value = 'down'
  }
}

/**
 * 读取带响应头的 SSE 流：返回 X-Trace-Id，文本逐块回调。
 * 流式接口无法用 axios，这里直接用 fetch 以拿到 response.headers。
 */
async function streamWithTrace(
  url: string,
  params: Record<string, string>,
  onChunk: (text: string) => void,
  signal: AbortSignal
): Promise<string> {
  const query = new URLSearchParams(params).toString()
  const response = await fetch(`${url}?${query}`, { signal, headers: { Accept: 'text/event-stream' } })
  if (!response.ok || !response.body) {
    let message = `请求失败：HTTP ${response.status}`
    try {
      const data = await response.clone().json()
      if (data?.message) message = data.message
    } catch {
      // 非 JSON 错误体保留状态码
    }
    throw new Error(message)
  }
  const traceId = response.headers.get('X-Trace-Id') || ''
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  const emit = (block: string) => {
    for (const raw of block.split('\n')) {
      const line = raw.endsWith('\r') ? raw.slice(0, -1) : raw
      if (line.startsWith('data:')) onChunk(line.slice(5).trimStart())
    }
  }
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const blocks = buffer.split('\n\n')
    buffer = blocks.pop() || ''
    blocks.forEach(emit)
  }
  if (buffer.trim()) emit(buffer)
  return traceId
}

// ============ 1. 对话链路 ============
const chatPrompt = ref('你好，请用一句话介绍你自己')
const chatAnswer = ref('')
const chatTraceId = ref('')
const chatLoading = ref(false)
let chatController: AbortController | null = null

async function sendChat() {
  if (!chatPrompt.value.trim() || chatLoading.value) return
  chatLoading.value = true
  chatAnswer.value = ''
  chatTraceId.value = ''
  errorMessage.value = ''
  chatController = new AbortController()
  try {
    const traceId = await streamWithTrace(
      streamUrls.observabilityChat,
      { prompt: chatPrompt.value },
      text => (chatAnswer.value += text),
      chatController.signal
    )
    chatTraceId.value = traceId
  } catch (e) {
    if ((e as Error).name !== 'AbortError') errorMessage.value = (e as Error).message
  } finally {
    chatLoading.value = false
  }
}

function stopChat() {
  chatController?.abort()
}

// ============ 2. 工具调用 ============
const toolPrompt = ref('杭州今天天气怎么样？')
const toolAnswer = ref('')
const toolTraceId = ref('')
const toolLoading = ref(false)
let toolController: AbortController | null = null

async function sendTool() {
  if (!toolPrompt.value.trim() || toolLoading.value) return
  toolLoading.value = true
  toolAnswer.value = ''
  toolTraceId.value = ''
  errorMessage.value = ''
  toolController = new AbortController()
  try {
    const traceId = await streamWithTrace(
      streamUrls.observabilityTools,
      { prompt: toolPrompt.value },
      text => (toolAnswer.value += text),
      toolController.signal
    )
    toolTraceId.value = traceId
  } catch (e) {
    if ((e as Error).name !== 'AbortError') errorMessage.value = (e as Error).message
  } finally {
    toolLoading.value = false
  }
}

function stopTool() {
  toolController?.abort()
}

// ============ 3. 自定义 ObservationHandler ============
const handlerMessage = ref('hi')
const handlerAnswer = ref('')
const handlerTraceId = ref('')
const handlerElapsed = ref<number | null>(null)
const handlerLoading = ref(false)
const events = ref<ObservationEvent[]>([])
const eventsLoading = ref(false)
let pollTimer: number | null = null

async function sendCustomChat() {
  if (!handlerMessage.value.trim() || handlerLoading.value) return
  handlerLoading.value = true
  handlerAnswer.value = ''
  handlerTraceId.value = ''
  handlerElapsed.value = null
  errorMessage.value = ''
  try {
    const res = await api.observability.get('/custom/observation/chat', {
      params: { message: handlerMessage.value }
    })
    handlerAnswer.value = res.data.answer
    handlerTraceId.value = res.data.traceId
    handlerElapsed.value = res.data.elapsedMs
    await refreshEvents()
  } catch (e) {
    errorMessage.value = (e as Error).message
  } finally {
    handlerLoading.value = false
  }
}

async function refreshEvents() {
  eventsLoading.value = true
  try {
    const res = await api.observability.get('/observability/observation/events', { params: { limit: 50 } })
    events.value = (res.data as ObservationEvent[]).slice().reverse()
  } catch (e) {
    errorMessage.value = (e as Error).message
  } finally {
    eventsLoading.value = false
  }
}

watch(activeTab, tab => {
  if (pollTimer) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
  if (tab === 'handler') {
    refreshEvents()
    pollTimer = window.setInterval(refreshEvents, 4000)
  }
})

// ============ 4. 向量与图片 ============
const embeddingText = ref('hello world.')
const embeddingResult = ref<{ dimension: number; elapsedMs: number; traceId: string } | null>(null)
const embeddingLoading = ref(false)
const imagePrompt = ref('生成一张苹果的图片')
const imageResult = ref<{ url: string; elapsedMs: number; traceId: string } | null>(null)
const imageLoading = ref(false)

async function runEmbedding() {
  if (embeddingLoading.value) return
  embeddingLoading.value = true
  errorMessage.value = ''
  try {
    const res = await api.observability.get('/observability/embedding', { params: { text: embeddingText.value } })
    embeddingResult.value = res.data
  } catch (e) {
    errorMessage.value = (e as Error).message
  } finally {
    embeddingLoading.value = false
  }
}

async function runImage() {
  if (imageLoading.value) return
  imageLoading.value = true
  errorMessage.value = ''
  imageResult.value = null
  try {
    const res = await api.observability.get('/observability/image/generate', { params: { prompt: imagePrompt.value } })
    imageResult.value = res.data
  } catch (e) {
    errorMessage.value = (e as Error).message
  } finally {
    imageLoading.value = false
  }
}

function shortTrace(traceId: string) {
  return traceId ? traceId.slice(0, 8) + '…' + traceId.slice(-4) : '-'
}

function phaseClass(phase: string) {
  if (phase === '开始') return 'start'
  if (phase === '结束') return 'stop'
  return 'error'
}

function formatTime(ts: number) {
  return new Date(ts).toLocaleTimeString('zh-CN', { hour12: false })
}

checkHealth()

onUnmounted(() => {
  chatController?.abort()
  toolController?.abort()
  if (pollTimer) window.clearInterval(pollTimer)
})
</script>

<template>
  <div class="observability-page">
    <section class="hero">
      <div class="hero-text">
        <h2>Spring AI 可观测性实验台</h2>
        <p>
          Spring AI 内置 Micrometer Observation 埋点，Chat / Embedding / Image / Tool 调用都会生成一条 trace；
          本页把 traceId 与自定义 ObservationHandler 的生命周期事件直接展示出来。
        </p>
      </div>
      <div class="hero-status">
        <span class="status-pill" :class="health">
          {{ health === 'up' ? '后端在线 :8103' : health === 'down' ? '后端离线' : '检测中…' }}
        </span>
        <a class="zipkin-link" href="http://localhost:9411" target="_blank" rel="noopener">打开本地 Zipkin ↗</a>
      </div>
    </section>

    <p v-if="errorMessage" class="error-banner">{{ errorMessage }}</p>

    <nav class="tab-bar">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="tab-btn"
        :class="{ active: activeTab === tab.key }"
        @click="activeTab = tab.key"
      >
        <span class="tab-label">{{ tab.label }}</span>
        <span class="tab-endpoint">{{ tab.endpoint }}</span>
      </button>
    </nav>

    <!-- 对话链路 -->
    <section v-if="activeTab === 'chat'" class="panel">
      <div class="panel-desc">
        流式聊天走 <code>GET /observability/chat/stream</code>，SSE 逐段返回文本；响应头
        <code>X-Trace-Id</code> 由服务端当前 Span 写入。观测开关在
        <code>spring.ai.chat.observations.log-prompt / log-completion</code>，详情可在服务端日志与 Zipkin 中查看。
      </div>
      <label class="field-label">Prompt</label>
      <textarea v-model="chatPrompt" rows="3" placeholder="输入对话内容…" />
      <div class="action-row">
        <button class="btn primary" :disabled="chatLoading" @click="sendChat">
          {{ chatLoading ? '对话中…' : '发送（流式）' }}
        </button>
        <button v-if="chatLoading" class="btn ghost" @click="stopChat">停止</button>
      </div>
      <div class="result-box">
        <div class="result-head">
          <span>模型输出</span>
          <a v-if="chatTraceId" class="trace-chip" :href="zipkinUrl(chatTraceId)" target="_blank" rel="noopener">
            traceId {{ chatTraceId }} ↗
          </a>
          <span v-else-if="chatLoading" class="trace-chip muted">等待响应头…</span>
        </div>
        <pre class="output">{{ chatAnswer || '（暂无输出）' }}</pre>
      </div>
    </section>

    <!-- 工具调用 -->
    <section v-if="activeTab === 'tools'" class="panel">
      <div class="panel-desc">
        模型根据问题自主决定是否调用本地天气工具（<code>WeatherService</code>，无需外部 API Key）。
        模型调用与工具调用会落在同一条 trace 下，可在 Zipkin 中看到嵌套的 Span。
      </div>
      <label class="field-label">问题</label>
      <input v-model="toolPrompt" type="text" placeholder="例如：杭州今天天气怎么样？" />
      <div class="action-row">
        <button class="btn primary" :disabled="toolLoading" @click="sendTool">
          {{ toolLoading ? '调用中…' : '发送（流式）' }}
        </button>
        <button v-if="toolLoading" class="btn ghost" @click="stopTool">停止</button>
      </div>
      <div class="result-box">
        <div class="result-head">
          <span>模型输出</span>
          <a v-if="toolTraceId" class="trace-chip" :href="zipkinUrl(toolTraceId)" target="_blank" rel="noopener">
            traceId {{ toolTraceId }} ↗
          </a>
          <span v-else-if="toolLoading" class="trace-chip muted">等待响应头…</span>
        </div>
        <pre class="output">{{ toolAnswer || '（暂无输出）' }}</pre>
      </div>
    </section>

    <!-- 自定义 ObservationHandler -->
    <section v-if="activeTab === 'handler'" class="panel">
      <div class="panel-desc">
        <code>CustomerObservationHandler</code> 只处理 <code>ChatModelObservationContext</code>：“开始”时追加低基数标签，“结束”时记录耗时，“异常”时记录错误。事件写入内存后由页面轮询展示——每次聊天请求内层可能触发多次模型观测。
      </div>
      <div class="handler-grid">
        <div class="handler-left">
          <label class="field-label">消息</label>
          <input v-model="handlerMessage" type="text" placeholder="输入一句话" @keyup.enter="sendCustomChat" />
          <div class="action-row">
            <button class="btn primary" :disabled="handlerLoading" @click="sendCustomChat">
              {{ handlerLoading ? '调用中…' : '同步聊天' }}
            </button>
            <button class="btn ghost" :disabled="eventsLoading" @click="refreshEvents">刷新事件</button>
          </div>
          <div class="result-box">
            <div class="result-head">
              <span>回答</span>
              <a
                v-if="handlerTraceId"
                class="trace-chip"
                :href="zipkinUrl(handlerTraceId)"
                target="_blank"
                rel="noopener"
              >
                traceId {{ shortTrace(handlerTraceId) }} ↗
              </a>
            </div>
            <pre class="output">{{ handlerAnswer || '（暂无输出）' }}</pre>
            <p v-if="handlerElapsed !== null" class="meta-line">端到端耗时 {{ handlerElapsed }} ms</p>
          </div>
        </div>
        <div class="handler-right">
          <div class="events-head">
            <span>最近观测事件</span>
            <span class="events-count">{{ events.length }} 条</span>
          </div>
          <div class="events-list">
            <p v-if="!events.length" class="empty-tip">暂无事件，发起一次聊天或等待轮询。</p>
            <div v-for="ev in events" :key="ev.id + ev.phase" class="event-item">
              <span class="phase" :class="phaseClass(ev.phase)">{{ ev.phase }}</span>
              <div class="event-main">
                <div class="event-title">
                  {{ ev.operationName || ev.contextualName || 'chat' }}
                  <span v-if="ev.durationMs !== null" class="duration">{{ ev.durationMs }} ms</span>
                </div>
                <div class="event-detail">{{ ev.detail }}</div>
                <div class="event-meta">
                  <span>{{ formatTime(ev.timestamp) }}</span>
                  <span v-if="ev.traceId">trace {{ shortTrace(ev.traceId) }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 向量与图片 -->
    <section v-if="activeTab === 'model'" class="panel">
      <div class="model-grid">
        <div class="model-card">
          <h4>Embedding</h4>
          <p class="card-desc">返回向量维度与耗时，向量本身不下发；演示 EmbeddingModel 观测埋点。</p>
          <label class="field-label">文本</label>
          <input v-model="embeddingText" type="text" />
          <div class="action-row">
            <button class="btn primary" :disabled="embeddingLoading" @click="runEmbedding">
              {{ embeddingLoading ? '计算中…' : '向量化' }}
            </button>
          </div>
          <div v-if="embeddingResult" class="kv-list">
            <div class="kv"><span>向量维度</span><b>{{ embeddingResult.dimension }}</b></div>
            <div class="kv"><span>耗时</span><b>{{ embeddingResult.elapsedMs }} ms</b></div>
            <div class="kv">
              <span>traceId</span>
              <a :href="zipkinUrl(embeddingResult.traceId)" target="_blank" rel="noopener">{{ shortTrace(embeddingResult.traceId) }} ↗</a>
            </div>
          </div>
        </div>
        <div class="model-card">
          <h4>文生图</h4>
          <p class="card-desc">调用 DashScope 生成图片，后端返回图片 URL 由浏览器直接加载。</p>
          <label class="field-label">提示词</label>
          <input v-model="imagePrompt" type="text" />
          <div class="action-row">
            <button class="btn primary" :disabled="imageLoading" @click="runImage">
              {{ imageLoading ? '生成中…' : '生成图片' }}
            </button>
          </div>
          <div v-if="imageResult" class="image-result">
            <img :src="imageResult.url" alt="生成结果" />
            <div class="kv-list">
              <div class="kv"><span>耗时</span><b>{{ imageResult.elapsedMs }} ms</b></div>
              <div class="kv">
                <span>traceId</span>
                <a :href="zipkinUrl(imageResult.traceId)" target="_blank" rel="noopener">{{ shortTrace(imageResult.traceId) }} ↗</a>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.observability-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.hero {
  display: flex;
  justify-content: space-between;
  gap: 20px;
  padding: 20px 24px;
  border-radius: 14px;
  background: linear-gradient(135deg, #172554, #1e3a8a 55%, #2563eb);
  color: #fff;
}

.hero-text h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.hero-text p {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
  color: #dbeafe;
  max-width: 760px;
}

.hero-status {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  justify-content: center;
  gap: 10px;
  flex-shrink: 0;
}

.status-pill {
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  background: rgba(255, 255, 255, 0.16);
}

.status-pill.up {
  background: #16a34a;
}

.status-pill.down {
  background: #dc2626;
}

.zipkin-link {
  color: #bfdbfe;
  font-size: 12px;
  text-decoration: none;
}

.zipkin-link:hover {
  color: #fff;
  text-decoration: underline;
}

.error-banner {
  margin: 0;
  padding: 10px 14px;
  border-radius: 10px;
  background: #fef2f2;
  color: #b91c1c;
  font-size: 13px;
  word-break: break-all;
}

.tab-bar {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.tab-btn {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  text-align: left;
  transition: all 0.15s;
}

.tab-btn:hover {
  border-color: #93c5fd;
}

.tab-btn.active {
  border-color: #2563eb;
  background: #eff6ff;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.12);
}

.tab-endpoint {
  font-size: 11px;
  color: #64748b;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  word-break: break-all;
}

.tab-label {
  font-size: 14px;
  font-weight: 600;
  color: #0f172a;
}


.panel {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.panel-desc {
  font-size: 13px;
  line-height: 1.75;
  color: #475569;
  background: #f8fafc;
  border-left: 3px solid #2563eb;
  border-radius: 8px;
  padding: 10px 14px;
}

code {
  background: #eef2ff;
  color: #3730a3;
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 12px;
}

.field-label {
  font-size: 12px;
  color: #64748b;
  font-weight: 600;
}

textarea,
input[type='text'] {
  width: 100%;
  box-sizing: border-box;
  padding: 10px 12px;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  font-size: 13px;
  font-family: inherit;
  outline: none;
  resize: vertical;
}

textarea:focus,
input[type='text']:focus {
  border-color: #2563eb;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12);
}

.action-row {
  display: flex;
  gap: 10px;
}

.btn {
  padding: 8px 18px;
  border-radius: 10px;
  border: 1px solid transparent;
  font-size: 13px;
  cursor: pointer;
}

.btn.primary {
  background: #2563eb;
  color: #fff;
}

.btn.primary:hover:not(:disabled) {
  background: #1d4ed8;
}

.btn.ghost {
  background: #fff;
  border-color: #cbd5e1;
  color: #334155;
}

.btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.result-box {
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  overflow: hidden;
}

.result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 14px;
  background: #f8fafc;
  font-size: 12px;
  color: #64748b;
  font-weight: 600;
}

.trace-chip {
  padding: 2px 10px;
  border-radius: 999px;
  background: #eff6ff;
  color: #1d4ed8;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-weight: 500;
  font-size: 11px;
  text-decoration: none;
  word-break: break-all;
}

.trace-chip:hover {
  background: #dbeafe;
}

.trace-chip.muted {
  background: #f1f5f9;
  color: #64748b;
}

.output {
  margin: 0;
  padding: 14px;
  min-height: 90px;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 13px;
  line-height: 1.75;
  font-family: inherit;
  color: #0f172a;
}

.meta-line {
  margin: 0;
  padding: 0 14px 12px;
  font-size: 12px;
  color: #64748b;
}

.handler-grid {
  display: grid;
  grid-template-columns: 1fr 1.2fr;
  gap: 18px;
}

.handler-left {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.handler-right {
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  min-height: 280px;
  max-height: 520px;
}

.events-head {
  display: flex;
  justify-content: space-between;
  padding: 10px 14px;
  background: #f8fafc;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  border-bottom: 1px solid #e2e8f0;
}

.events-count {
  color: #64748b;
  font-weight: 400;
}

.events-list {
  overflow: auto;
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.empty-tip {
  margin: 24px auto;
  color: #94a3b8;
  font-size: 13px;
}

.event-item {
  display: flex;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
}

.phase {
  align-self: flex-start;
  padding: 2px 8px;
  border-radius: 6px;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.04em;
  flex-shrink: 0;
}

.phase.start {
  background: #dcfce7;
  color: #15803d;
}

.phase.stop {
  background: #dbeafe;
  color: #1d4ed8;
}

.phase.error {
  background: #fee2e2;
  color: #b91c1c;
}

.event-main {
  min-width: 0;
  flex: 1;
}

.event-title {
  font-size: 12px;
  font-weight: 600;
  color: #1e293b;
  display: flex;
  gap: 8px;
  align-items: center;
}

.duration {
  font-weight: 400;
  color: #2563eb;
}

.event-detail {
  margin-top: 3px;
  font-size: 11px;
  color: #64748b;
  line-height: 1.55;
  word-break: break-all;
}

.event-meta {
  margin-top: 3px;
  display: flex;
  gap: 12px;
  font-size: 11px;
  color: #94a3b8;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.model-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
}

.model-card {
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.model-card h4 {
  margin: 0;
  font-size: 15px;
  color: #0f172a;
}

.card-desc {
  margin: 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.6;
}

.kv-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 4px;
}

.kv {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  font-size: 13px;
  color: #475569;
}

.kv a {
  color: #1d4ed8;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  text-decoration: none;
}

.image-result img {
  display: block;
  width: 100%;
  max-height: 260px;
  height: auto;
  object-fit: contain;
  background: #f8fafc;
  border-radius: 10px;
  margin-bottom: 10px;
  border: 1px solid #e2e8f0;
}

@media (max-width: 960px) {
  .tab-bar {
    grid-template-columns: 1fr 1fr;
  }

  .handler-grid,
  .model-grid {
    grid-template-columns: 1fr;
  }

  .hero {
    flex-direction: column;
  }

  .hero-status {
    align-items: flex-start;
  }
}
</style>
