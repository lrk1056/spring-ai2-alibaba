<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { api } from '../api/courses'

interface Meta {
  model: string
  ready: boolean
  questionTypes: string[]
}

interface SampleTicket {
  ticketId: string
  content: string
}

interface ChoiceResult {
  value: string
  label: string
  confidence: number
  probabilities: Record<string, number>
  rankedOptions: string[]
}

interface YesNoResult {
  yes: boolean
  probability: number
}

interface ScoreResult {
  score: number
  nearestLevel: number
  label: string
  confidence: number
  probabilities: number[]
}

interface TriageResponse {
  ticketId: string
  model: string
  department: ChoiceResult
  escalate: YesNoResult
  severity: ScoreResult
  latencyMs: number
}

const departmentLabels: Record<string, string> = {
  technical: '技术支持',
  billing: '计费与订单',
  account: '账号与权限',
  other: '其他'
}

const severityLabels = ['咨询', '轻微', '部分受阻', '核心不可用', '资损或安全']

const localSamples = [
  {
    label: '登录故障',
    ticketId: 'T-2026-001',
    content: '用户反馈：今天 10:20 开始，企业版控制台登录后一直提示 502，刷新和换浏览器都不行。我们下午要给客户演示，麻烦尽快处理。'
  },
  {
    label: '发票问题',
    ticketId: 'T-2026-002',
    content: '我们已经在 9 月 10 日付款成功，但发票一直没有开具，财务催得很急。请确认什么时候可以开票。'
  },
  {
    label: '账号封禁',
    ticketId: 'T-2026-003',
    content: '同事的账号突然被提示违规封禁，无法登录后台，里面还有正在运行的项目，请尽快核实并解封。'
  }
]

const form = reactive({
  ticketId: 'T-2026-001',
  content: localSamples[0].content
})
const meta = ref<Meta | null>(null)
const loading = ref(false)
const error = ref('')
const result = ref<TriageResponse | null>(null)

onMounted(async () => {
  try {
    const [metaResponse, sampleResponse] = await Promise.all([
      api.decision.get<Meta>('/decision/meta'),
      api.decision.get<SampleTicket>('/decision/sample')
    ])
    meta.value = metaResponse.data
    form.ticketId = sampleResponse.data.ticketId
    form.content = sampleResponse.data.content
  } catch (err) {
    error.value = messageOf(err)
  }
})

function applySample(sample: { ticketId: string; content: string }) {
  form.ticketId = sample.ticketId
  form.content = sample.content
  result.value = null
  error.value = ''
}

async function loadSample() {
  try {
    const { data } = await api.decision.get<SampleTicket>('/decision/sample')
    applySample(data)
  } catch (err) {
    error.value = messageOf(err)
  }
}

async function run() {
  if (!form.content.trim()) {
    error.value = '请先输入工单内容'
    return
  }
  loading.value = true
  error.value = ''
  result.value = null
  try {
    const { data } = await api.decision.post<TriageResponse>('/decision/triage', {
      ticketId: form.ticketId,
      content: form.content
    })
    result.value = data
  } catch (err) {
    error.value = messageOf(err)
  } finally {
    loading.value = false
  }
}

function sortedEntries(probabilities: Record<string, number>) {
  return Object.entries(probabilities).sort((a, b) => b[1] - a[1])
}

function pct(value: number) {
  const number = Number.isFinite(value) ? value : 0
  return `${(Math.max(0, Math.min(1, number)) * 100).toFixed(1)}%`
}

function barWidth(value: number) {
  const number = Number.isFinite(value) ? value : 0
  return `${Math.max(0, Math.min(1, number)) * 100}%`
}

function messageOf(err: unknown) {
  const exception = err as { response?: { data?: { message?: string } }; message?: string }
  return exception.response?.data?.message || exception.message || '请求失败'
}
</script>

<template>
  <div class="view decision-view">
    <p class="tip">
      DecisionModel 是区别于 ChatModel 的“短决策”接口：一次调用可以同时回答
      <strong>选择题（choice）</strong>、<strong>是非题（noul）</strong> 和
      <strong>评分题（score）</strong>。本页调用百炼 <code>decision-model</code> 完成工单分诊。
    </p>

    <div class="decision-layout">
      <section class="decision-card">
        <div class="card-title">
          <div>
            <span class="kicker">INPUT</span>
            <h3>工单内容</h3>
          </div>
          <span class="ready-badge" :class="{ ready: meta?.ready }">
            {{ meta?.ready ? '已配置' : '未配置' }}
          </span>
        </div>

        <label class="field">
          <span>工单编号</span>
          <input v-model="form.ticketId" type="text" placeholder="T-2026-001" />
        </label>

        <label class="field">
          <span>工单正文</span>
          <textarea v-model="form.content" rows="8" placeholder="粘贴客户工单、评论或待分类文本"></textarea>
        </label>

        <div class="preset-row">
          <button v-for="sample in localSamples" :key="sample.ticketId" class="preset" @click="applySample(sample)">
            {{ sample.label }}
          </button>
        </div>

        <div class="btn-row">
          <button class="btn primary" :disabled="loading" @click="run">
            {{ loading ? '决策中…' : '执行决策' }}
          </button>
          <button class="btn" :disabled="loading" @click="loadSample">重新载入示例</button>
        </div>

        <div v-if="meta" class="meta-line">
          模型 <code>{{ meta.model }}</code> · 题型
          <code>{{ meta.questionTypes.join(' / ') }}</code>
        </div>

        <div v-if="meta && !meta.ready" class="notice">
          当前未配置百炼工作空间。请设置 <code>AI_DASHSCOPE_API_KEY</code> 和
          <code>AI_DASHSCOPE_DECISION_BASE_URL</code>（格式：
          <code>https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode</code>）后重启后端。
        </div>

        <div v-if="error" class="error-tip">
          <span>{{ error }}</span>
          <button type="button" @click="error = ''">×</button>
        </div>
      </section>

      <section class="decision-card result-panel">
        <div v-if="loading" class="loading">
          <span class="spinner"></span>
          正在请求 decision-model…
        </div>

        <div v-else-if="!result" class="empty">
          执行一次决策，查看部门、升级判断和严重程度三类答案
        </div>

        <template v-else>
          <div class="result-head">
            <div>
              <span class="kicker">TRIAGE RESULT</span>
              <h3>{{ result.ticketId }}</h3>
            </div>
            <span class="latency">{{ result.latencyMs }} ms</span>
          </div>

          <div class="answer-grid">
            <article class="answer-card">
              <div class="answer-label">部门选择 · choice</div>
              <div class="answer-main">{{ result.department.label }}</div>
              <div class="confidence">置信度 {{ pct(result.department.confidence) }}</div>
              <div class="prob-list">
                <div v-for="[key, value] in sortedEntries(result.department.probabilities)" :key="key" class="prob-row">
                  <span class="prob-label">{{ departmentLabels[key] || key }}</span>
                  <span class="prob-track"><span :style="{ width: barWidth(value) }"></span></span>
                  <span class="prob-value">{{ pct(value) }}</span>
                </div>
              </div>
            </article>

            <article class="answer-card" :class="result.escalate.yes ? 'escalate' : 'no-escalate'">
              <div class="answer-label">是否升级 · noul</div>
              <div class="answer-main">{{ result.escalate.yes ? '建议升级人工' : '无需升级' }}</div>
              <div class="confidence">“是”的概率 {{ pct(result.escalate.probability) }}</div>
              <div class="hint">
                {{ result.escalate.yes ? '涉及核心故障、资损/安全或用户明确要求人工。' : '可由一线或自助流程继续处理。' }}
              </div>
            </article>

            <article class="answer-card score-card">
              <div class="answer-label">严重程度 · score</div>
              <div class="score-line">
                <span class="score-value">{{ result.severity.score.toFixed(2) }}</span>
                <span class="score-max">/ 4</span>
                <span class="score-label">{{ result.severity.label }}</span>
              </div>
              <div class="confidence">置信度 {{ pct(result.severity.confidence) }}</div>
              <div class="prob-list">
                <div v-for="(value, index) in result.severity.probabilities" :key="index" class="prob-row">
                  <span class="prob-label">{{ severityLabels[index] || `等级 ${index}` }}</span>
                  <span class="prob-track"><span :style="{ width: barWidth(value) }"></span></span>
                  <span class="prob-value">{{ pct(value) }}</span>
                </div>
              </div>
            </article>
          </div>

          <details class="raw">
            <summary>查看原始 JSON</summary>
            <pre>{{ JSON.stringify(result, null, 2) }}</pre>
          </details>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.decision-view code { background: #eef2ff; color: #3730a3; padding: 1px 5px; border-radius: 4px; }
.decision-layout { display: grid; grid-template-columns: minmax(320px, 0.85fr) minmax(460px, 1.15fr); gap: 16px; align-items: start; }
.decision-card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px; }
.card-title, .result-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.card-title h3, .result-head h3 { margin: 2px 0 0; font-size: 17px; }
.kicker { color: #9ca3af; font-size: 10px; font-weight: 700; letter-spacing: .12em; }
.ready-badge { border-radius: 999px; padding: 4px 10px; font-size: 11px; color: #b45309; background: #fffbeb; border: 1px solid #fde68a; }
.ready-badge.ready { color: #047857; background: #ecfdf5; border-color: #a7f3d0; }
.field { display: flex; flex-direction: column; gap: 6px; margin-bottom: 14px; font-size: 12px; color: #4b5563; }
.field input, .field textarea { width: 100%; border: 1px solid #d1d5db; border-radius: 6px; padding: 9px 10px; font: inherit; font-size: 13px; color: #111827; resize: vertical; }
.field input:focus, .field textarea:focus { outline: 2px solid #bfdbfe; border-color: #2563eb; }
.preset-row { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 14px; }
.preset { border: 1px dashed #93c5fd; background: #eff6ff; color: #1d4ed8; padding: 4px 10px; border-radius: 12px; cursor: pointer; font-size: 12px; }
.meta-line { color: #6b7280; font-size: 12px; margin-top: 4px; }
.notice { margin-top: 14px; padding: 10px 12px; background: #fffbeb; border: 1px solid #fde68a; border-radius: 6px; color: #92400e; font-size: 12px; line-height: 1.6; }
.result-panel { min-height: 420px; }
.answer-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.answer-card { border: 1px solid #e5e7eb; background: #f9fafb; border-radius: 8px; padding: 14px; }
.answer-card.escalate { background: #fff7ed; border-color: #fed7aa; }
.answer-card.no-escalate { background: #f0fdf4; border-color: #bbf7d0; }
.answer-card.score-card { grid-column: 1 / -1; }
.answer-label { color: #6b7280; font-size: 11px; margin-bottom: 8px; }
.answer-main { font-size: 20px; font-weight: 700; color: #111827; line-height: 1.3; }
.confidence { color: #6b7280; font-size: 12px; margin-top: 5px; }
.hint { color: #78716c; font-size: 12px; line-height: 1.6; margin-top: 12px; }
.score-line { display: flex; align-items: baseline; gap: 6px; }
.score-value { font-size: 34px; font-weight: 800; color: #1d4ed8; line-height: 1; }
.score-max { color: #9ca3af; font-size: 14px; }
.score-label { margin-left: 8px; color: #374151; font-weight: 600; }
.prob-list { display: flex; flex-direction: column; gap: 7px; margin-top: 12px; }
.prob-row { display: grid; grid-template-columns: 74px 1fr 48px; gap: 8px; align-items: center; font-size: 11px; color: #4b5563; }
.prob-track { height: 6px; background: #e5e7eb; border-radius: 999px; overflow: hidden; }
.prob-track span { display: block; height: 100%; background: #3b82f6; border-radius: inherit; }
.score-card .prob-track span { background: #8b5cf6; }
.prob-value { text-align: right; color: #6b7280; font-variant-numeric: tabular-nums; }
.latency { color: #6b7280; font-size: 12px; background: #f3f4f6; border-radius: 999px; padding: 4px 10px; }
.raw { margin-top: 16px; font-size: 12px; }
.raw summary { color: #2563eb; cursor: pointer; }
.raw pre { background: #0f172a; color: #a5f3fc; padding: 12px; border-radius: 6px; overflow: auto; max-height: 280px; font-size: 11px; line-height: 1.5; }
@media (max-width: 1000px) {
  .decision-layout { grid-template-columns: 1fr; }
  .result-panel { min-height: 0; }
}
</style>
