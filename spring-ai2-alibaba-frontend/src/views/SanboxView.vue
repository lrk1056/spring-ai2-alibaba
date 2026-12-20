<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { api } from '../api/courses'

/**
 * 课程17 · 沙箱工具
 *
 * 后端复刻自官方示例 sandbox-simple-tool：
 * - 本地函数工具：计算器四则运算（add/subtract/multiply/divide）+ 天气模拟（getWeather）
 * - Docker 沙箱工具：runPythonCode / runShellCommand / browserNavigate
 * - ReactAgent 负责编排：模型推理 → 选工具 → 执行 → 观察结果 → 继续推理
 *
 * 页面交互设计：
 * 1. 顶部健康检查 + 工具清单（按分类展示），帮助理解"Agent 到底能用哪些工具"
 * 2. 对话区：输入消息或点预设问题 → POST /sanbox/chat → 展示回答与耗时
 * 3. 预设问题覆盖每一类工具，便于观察"哪句话触发哪个工具"
 * 4. 重置按钮：DELETE /sanbox/reset 清空对话
 */
interface ToolItem {
  name: string
  description: string
  category: string
}

interface ChatMessage {
  role: 'user' | 'assistant'
  text: string
  latencyMs?: number
  engine?: string
  error?: boolean
}

const CATEGORY_META: Record<string, { label: string; color: string }> = {
  calculator: { label: '计算器', color: '#1d4ed8' },
  weather: { label: '天气', color: '#047857' },
  sandbox: { label: '沙箱', color: '#b45309' }
}

const healthOk = ref<boolean | null>(null)
const tools = ref<ToolItem[]>([])
const toolsLoading = ref(false)
const toolsError = ref('')

const sending = ref(false)
const input = ref('')
const messages = reactive<ChatMessage[]>([])

/** 调用引擎：同一套工具与提示词，两种编排方式，可切换对比 */
type Engine = 'react-agent' | 'chat-client'
const engine = ref<Engine>('react-agent')
const engines = [
  { value: 'react-agent' as Engine, label: 'ReactAgent', desc: '图编排 · 过程可观测' },
  { value: 'chat-client' as Engine, label: 'ChatClient', desc: '模型直连 · 循环黑盒' }
]

function engineLabel(value?: string) {
  return value === 'chat-client' ? 'ChatClient' : 'ReactAgent'
}

/** 预设问题：每类工具各一条，便于对照"输入 → 触发工具" */
const samples = [
  { label: '计算器', query: '请计算 128 乘以 365 等于多少？' },
  { label: '天气', query: '杭州今天天气怎么样？' },
  { label: 'Python 沙箱', query: '用 Python 计算斐波那契数列第 30 项的值' },
  { label: 'Shell 沙箱', query: '在沙箱里执行命令，看看当前目录下有哪些文件' },
  { label: '浏览器沙箱', query: '帮我打开 https://example.com 并告诉我页面标题' }
]

const groupedTools = computed(() => {
  const groups: Record<string, ToolItem[]> = {}
  for (const tool of tools.value) {
    const key = CATEGORY_META[tool.category] ? tool.category : 'other'
    ;(groups[key] ||= []).push(tool)
  }
  return groups
})

onMounted(refresh)

async function refresh() {
  toolsLoading.value = true
  toolsError.value = ''
  // 健康检查
  try {
    await api.sanbox.get('/sanbox/health')
    healthOk.value = true
  } catch {
    healthOk.value = false
  }
  // 工具清单
  try {
    const { data } = await api.sanbox.get<ToolItem[]>('/sanbox/tools')
    tools.value = data
  } catch (err) {
    toolsError.value = messageOf(err)
  } finally {
    toolsLoading.value = false
  }
}

function applySample(query: string) {
  input.value = query
}

async function send() {
  const text = input.value.trim()
  if (!text || sending.value) return
  input.value = ''
  messages.push({ role: 'user', text })
  sending.value = true
  const startedAt = performance.now()
  try {
    const { data } = await api.sanbox.post('/sanbox/chat', {
      message: text,
      sessionId: 'frontend-demo',
      mode: engine.value
    })
    messages.push({
      role: 'assistant',
      text: data.message,
      latencyMs: Math.round(performance.now() - startedAt),
      engine: data.engine
    })
  } catch (err) {
    messages.push({ role: 'assistant', text: messageOf(err), error: true })
  } finally {
    sending.value = false
  }
}

async function reset() {
  messages.length = 0
  try {
    await api.sanbox.delete('/sanbox/reset', { params: { sessionId: 'frontend-demo' } })
  } catch {
    /* 重置失败不阻塞页面 */
  }
}

function messageOf(err: unknown) {
  const exception = err as { response?: { data?: { message?: string } }; message?: string }
  return exception.response?.data?.message || exception.message || '请求失败'
}

function categoryMeta(category: string) {
  return CATEGORY_META[category] || { label: '其他', color: '#6b7280' }
}
</script>

<template>
  <div class="view sanbox-view">
    <div class="sanbox-layout">
      <!-- 左栏：服务状态 + 工具清单 -->
      <section class="sanbox-card side">
        <div class="card-title">
          <div>
            <span class="kicker">RUNTIME</span>
            <h3>服务状态</h3>
          </div>
          <span class="status-badge" :class="healthOk ? 'ok' : healthOk === false ? 'no' : 'unknown'">
            {{ healthOk === null ? '检测中…' : healthOk ? '后端在线 :8099' : '后端离线' }}
          </span>
        </div>
        <div class="meta-line">
          模型 <code>qwen-plus</code> · 沙箱 <code>BaseSandbox / BrowserSandbox</code> · 需要本机 Docker
        </div>

        <div class="card-title tools-title">
          <div>
            <span class="kicker">TOOLS</span>
            <h3>工具清单</h3>
          </div>
          <button class="btn small" :disabled="toolsLoading" @click="refresh">
            {{ toolsLoading ? '刷新中…' : '刷新' }}
          </button>
        </div>

        <div v-if="toolsError" class="error-tip">{{ toolsError }}</div>

        <div v-for="(list, category) in groupedTools" :key="category" class="tool-group">
          <div class="group-label" :style="{ color: categoryMeta(category).color }">
            {{ categoryMeta(category).label }}
          </div>
          <div v-for="tool in list" :key="tool.name" class="tool-item">
            <code>{{ tool.name }}</code>
            <span>{{ tool.description }}</span>
          </div>
        </div>

        <div class="notice">
          沙箱工具首次调用需要拉取 Docker 镜像，可能等待较久；本地计算器/天气工具则始终即时返回。
        </div>
      </section>

      <!-- 右栏：对话区 -->
      <section class="sanbox-card chat">
        <div class="card-title">
          <div>
            <span class="kicker">CHAT</span>
            <h3>与沙箱 Agent 对话</h3>
          </div>
          <button class="btn small" :disabled="sending || messages.length === 0" @click="reset">
            重置会话
          </button>
        </div>

        <div class="engine-row">
          <button
            v-for="opt in engines"
            :key="opt.value"
            class="engine-card"
            :class="{ active: engine === opt.value }"
            :disabled="sending"
            @click="engine = opt.value"
          >
            <strong>{{ opt.label }}</strong>
            <span>{{ opt.desc }}</span>
          </button>
        </div>

        <div class="preset-row">
          <button
            v-for="sample in samples"
            :key="sample.label"
            class="preset"
            :disabled="sending"
            @click="applySample(sample.query)"
          >
            {{ sample.label }}
          </button>
        </div>

        <div class="messages" :class="{ empty: messages.length === 0 }">
          <p v-if="messages.length === 0" class="empty-tip">
            选一种调用引擎，点预设问题或直接输入消息。同一问题可切换引擎重问，对比回答与耗时。
          </p>
          <div
            v-for="(msg, index) in messages"
            :key="index"
            class="bubble"
            :class="[msg.role, { error: msg.error }]"
          >
            <div class="bubble-text">{{ msg.text }}</div>
            <div v-if="msg.latencyMs" class="bubble-meta">
              {{ engineLabel(msg.engine) }} · {{ msg.latencyMs }} ms
            </div>
          </div>
          <div v-if="sending" class="loading">
            <span class="spinner"></span>
            Agent 推理中…（若触发沙箱工具，需等待容器启动）
          </div>
        </div>

        <div class="composer">
          <textarea
            v-model="input"
            rows="2"
            placeholder="输入消息，例如：用 Python 打印 1 到 10 的平方"
            @keydown.enter.exact.prevent="send"
          ></textarea>
          <button class="btn primary" :disabled="sending || !input.trim()" @click="send">
            {{ sending ? '发送中…' : '发送' }}
          </button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.sanbox-view {
  /* 课程17 页面不受全局 1400px 限制：对话区需要尽量宽 */
  max-width: none;
}
.sanbox-view code { background: #eef2ff; color: #3730a3; padding: 1px 5px; border-radius: 4px; }
.sanbox-layout { display: grid; grid-template-columns: minmax(320px, 0.72fr) minmax(640px, 1.75fr); gap: 16px; align-items: start; }
.sanbox-card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px; }
.card-title { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.card-title h3 { margin: 4px 0 0; font-size: 16px; }
.kicker { color: #9ca3af; font-size: 10px; font-weight: 700; letter-spacing: .12em; }
.tools-title { margin-top: 18px; }
.status-badge { border-radius: 999px; padding: 4px 10px; font-size: 12px; font-weight: 600; white-space: nowrap; }
.status-badge.ok { color: #047857; background: #ecfdf5; border: 1px solid #a7f3d0; }
.status-badge.no { color: #b91c1c; background: #fef2f2; border: 1px solid #fecaca; }
.status-badge.unknown { color: #6b7280; background: #f3f4f6; border: 1px solid #e5e7eb; }
.meta-line { color: #6b7280; font-size: 12px; margin-bottom: 6px; }
.tool-group { margin-top: 10px; }
.group-label { font-size: 11px; font-weight: 700; letter-spacing: .06em; margin-bottom: 6px; }
.tool-item { display: flex; align-items: baseline; gap: 8px; padding: 6px 8px; border: 1px solid #f3f4f6; border-radius: 6px; margin-bottom: 4px; }
.tool-item code { font-size: 12px; flex-shrink: 0; }
.tool-item span { color: #6b7280; font-size: 12px; }
.notice { margin-top: 14px; padding: 10px 12px; background: #fffbeb; border: 1px solid #fde68a; border-radius: 6px; color: #92400e; font-size: 12px; line-height: 1.6; }
.engine-row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-bottom: 14px; }
.engine-card { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; text-align: left; background: #f9fafb; border: 1px solid #e5e7eb; border-radius: 8px; padding: 10px 12px; cursor: pointer; font: inherit; }
.engine-card strong { font-size: 13px; color: #111827; }
.engine-card span { font-size: 11px; color: #6b7280; }
.engine-card.active { background: #eff6ff; border-color: #2563eb; box-shadow: inset 0 0 0 1px #2563eb; }
.engine-card.active strong { color: #1d4ed8; }
.engine-card:disabled { opacity: .6; cursor: not-allowed; }
.preset-row { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 14px; }
.preset { border: 1px dashed #93c5fd; background: #eff6ff; color: #1d4ed8; padding: 4px 10px; border-radius: 12px; cursor: pointer; font-size: 12px; }
.preset:disabled { opacity: .5; cursor: not-allowed; }
.messages { display: flex; flex-direction: column; gap: 10px; min-height: 560px; max-height: 800px; overflow: auto; padding: 4px; }
.messages.empty { justify-content: center; align-items: center; }
.empty-tip { color: #9ca3af; font-size: 13px; }
.bubble { max-width: 82%; padding: 10px 12px; border-radius: 10px; font-size: 13px; line-height: 1.7; }
.bubble.user { align-self: flex-end; background: #2563eb; color: #fff; border-bottom-right-radius: 3px; white-space: pre-wrap; }
.bubble.assistant { align-self: flex-start; background: #f9fafb; border: 1px solid #e5e7eb; color: #111827; border-bottom-left-radius: 3px; white-space: pre-wrap; }
.bubble.error { background: #fef2f2; border-color: #fecaca; color: #b91c1c; }
.bubble-meta { margin-top: 6px; font-size: 11px; opacity: .7; text-align: right; }
.loading { display: flex; align-items: center; gap: 8px; color: #6b7280; font-size: 13px; }
.spinner { width: 14px; height: 14px; border: 2px solid #bfdbfe; border-top-color: #2563eb; border-radius: 50%; animation: spin .8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
.composer { display: flex; gap: 10px; margin-top: 14px; align-items: flex-end; }
.composer textarea { flex: 1; border: 1px solid #d1d5db; border-radius: 6px; padding: 9px 10px; font: inherit; font-size: 13px; color: #111827; resize: vertical; }
.composer textarea:focus { outline: 2px solid #bfdbfe; border-color: #2563eb; }
.btn { border: 1px solid #d1d5db; background: #fff; color: #374151; border-radius: 6px; padding: 9px 14px; cursor: pointer; font: inherit; font-size: 13px; }
.btn.primary { background: #2563eb; border-color: #2563eb; color: #fff; font-weight: 600; }
.btn.small { padding: 5px 12px; font-size: 12px; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
.error-tip { background: #fef2f2; border: 1px solid #fecaca; color: #b91c1c; border-radius: 6px; padding: 8px 10px; font-size: 12px; margin-bottom: 8px; }
@media (max-width: 1000px) {
  .sanbox-layout { grid-template-columns: 1fr; }
}
</style>
