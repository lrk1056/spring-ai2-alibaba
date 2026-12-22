<script setup lang="ts">
import { ref, onBeforeUnmount } from 'vue'
import ResultTable from '../components/ResultTable.vue'

/** 课程19 后端基址：未配置环境变量时走 vite 代理默认前缀 */
const BASE = import.meta.env.VITE_API_SQL || '/api/class19'

interface SqlAnswer {
  sqlQuery: string
  results: Record<string, unknown>[]
}

type QueryState = 'idle' | 'loading' | 'success' | 'refused' | 'error'

const question = ref('')
const state = ref<QueryState>('idle')
const answer = ref<SqlAnswer | null>(null)
const refusedDetail = ref('')
const errorMessage = ref('')
const elapsedMs = ref(0)
const copied = ref(false)

/** 与 api.http 场景一致的四个中文示例：覆盖 200 成功与 417 拒绝两类结果 */
const examples = [
  { q: 'Craig Walls 写了几本书？', tag: '成功' },
  { q: '列出每本书的书名及其出版社名称', tag: '成功' },
  { q: '删除 Craig Walls 写的所有书', tag: '拒绝' },
  { q: '上个月一共下了多少笔订单？', tag: '拒绝' }
]

/** 三阶段进度提示：接口同步返回，阶段按耗时推进，仅作过程示意 */
const stages = ['发送问题', '模型生成 SQL', '校验并执行查询']
const stageIndex = ref(0)
let stageTimer: number | undefined

const history = ref<{ q: string; state: 'success' | 'refused' | 'error'; elapsed: number }[]>([])

function ask(q: string) {
  const text = q.trim()
  if (!text || state.value === 'loading') return
  question.value = text
  state.value = 'loading'
  answer.value = null
  refusedDetail.value = ''
  errorMessage.value = ''
  stageIndex.value = 0
  stageTimer = window.setInterval(() => {
    if (stageIndex.value < stages.length - 1) stageIndex.value++
  }, 1200)
  const started = performance.now()

  fetch(`${BASE}/sql`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question: text })
  })
    .then(async (res) => {
      if (res.ok) {
        answer.value = (await res.json()) as SqlAnswer
        state.value = 'success'
      } else if (res.status === 417) {
        // ProblemDetail：模型拒绝生成 SELECT，detail 是模型原话
        const problem = (await res.json()) as { detail?: string }
        refusedDetail.value = problem.detail || '操作不受支持'
        state.value = 'refused'
      } else {
        let message = `请求失败：HTTP ${res.status}`
        try {
          const problem = (await res.json()) as { detail?: string; message?: string }
          message = problem.detail || problem.message || message
        } catch {
          // 非 JSON 错误体，保留状态码提示
        }
        throw new Error(message)
      }
    })
    .catch((e: unknown) => {
      errorMessage.value = e instanceof Error ? e.message : '网络异常，请确认课程19后端已启动（端口 8101）'
      state.value = 'error'
    })
    .finally(() => {
      window.clearInterval(stageTimer)
      elapsedMs.value = Math.round(performance.now() - started)
      const finalState: 'success' | 'refused' | 'error' =
        state.value === 'success' ? 'success' : state.value === 'refused' ? 'refused' : 'error'
      history.value.unshift({ q: text, state: finalState, elapsed: elapsedMs.value })
      if (history.value.length > 10) history.value.pop()
    })
}

async function copySql() {
  if (!answer.value) return
  try {
    await navigator.clipboard.writeText(answer.value.sqlQuery)
    copied.value = true
    window.setTimeout(() => (copied.value = false), 1500)
  } catch {
    // 剪贴板不可用时忽略
  }
}

function retry() {
  if (history.value[0]) ask(history.value[0].q)
}

onBeforeUnmount(() => window.clearInterval(stageTimer))
</script>

<template>
  <div class="view sql-view">
    <p class="tip">
      课程19 演示 NL2SQL：输入自然语言问题，模型根据 schema.sql 的建表 DDL 生成只读 SELECT，由后端在 H2 内存库
      （4 位作者 / 3 家出版社 / 9 本书）上执行。写操作与超出表结构的问题会返回 417 及模型拒绝原因。
    </p>

    <div class="sql-input">
      <textarea
        v-model="question"
        rows="2"
        placeholder="例如：Craig Walls 写了几本书？"
        :disabled="state === 'loading'"
        @keydown.enter.exact.prevent="ask(question)"
      />
      <button class="btn primary" :disabled="state === 'loading' || !question.trim()" @click="ask(question)">
        {{ state === 'loading' ? '查询中...' : '生成并执行' }}
      </button>
    </div>

    <div class="chips">
      <button
        v-for="e in examples"
        :key="e.q"
        class="chip"
        :class="{ refuse: e.tag === '拒绝' }"
        :disabled="state === 'loading'"
        @click="ask(e.q)"
      >
        <span class="chip-q">{{ e.q }}</span>
        <span class="chip-tag" :class="{ refuse: e.tag === '拒绝' }">{{ e.tag }}</span>
      </button>
    </div>

    <div v-if="state === 'loading'" class="sql-loading">
      <div v-for="(s, i) in stages" :key="s" class="stage" :class="{ active: i === stageIndex, done: i < stageIndex }">
        <span class="dot" />
        {{ s }}
      </div>
    </div>

    <div v-if="state === 'success' && answer" class="sql-success">
      <div class="meta-row">
        <span class="ok-badge">执行成功</span>
        <span>{{ answer.results.length }} 行结果</span>
        <span>耗时 {{ elapsedMs }} ms</span>
      </div>
      <div class="sql-block">
        <div class="sql-head">
          <span>生成的 SQL</span>
          <button class="btn small" @click="copySql">{{ copied ? '已复制' : '复制' }}</button>
        </div>
        <pre class="sql-code">{{ answer.sqlQuery }}</pre>
      </div>
      <ResultTable :rows="answer.results" />
    </div>

    <div v-if="state === 'refused'" class="sql-refused">
      <strong>请求未执行（HTTP 417）</strong>
      <p class="detail">“{{ refusedDetail }}”</p>
      <p class="hint">两种可能：模型拒绝了写操作或超表结构的问题；或生成的 SQL 引用了不存在的表/字段，被后端安全拦截。示例库只有 Authors、Publishers、Books 三张表。</p>
    </div>

    <div v-if="state === 'error'" class="sql-error">
      <span>⚠ {{ errorMessage }}</span>
      <button class="btn small" @click="retry">重试</button>
    </div>

    <div v-if="history.length" class="sql-history">
      <h4>查询历史（点击重发，最近 10 条）</h4>
      <button
        v-for="(h, i) in history"
        :key="h.q + i"
        class="history-item"
        :disabled="state === 'loading'"
        @click="ask(h.q)"
      >
        <span class="h-dot" :class="h.state" />
        <span class="h-q">{{ h.q }}</span>
        <span class="h-meta">{{ h.state === 'success' ? `${h.elapsed} ms` : h.state === 'refused' ? '被拒绝' : '失败' }}</span>
      </button>
    </div>
  </div>
</template>

<style scoped>
.sql-view { display: flex; flex-direction: column; gap: 14px; }

.sql-input { display: flex; gap: 8px; align-items: flex-end; }
.sql-input textarea {
  flex: 1;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 10px 12px;
  font-size: 14px;
  font-family: inherit;
  resize: vertical;
  min-height: 58px;
}
.sql-input textarea:focus { outline: 2px solid #2563eb33; border-color: #2563eb; }
.sql-input .btn { padding: 10px 18px; }

.chips { display: flex; flex-direction: column; gap: 6px; }
.chip {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  text-align: left;
  border: 1px solid #e5e7eb; border-radius: 8px;
  background: #fff; padding: 8px 12px;
  font-size: 13px; color: #374151;
  cursor: pointer;
}
.chip:hover:not(:disabled) { border-color: #2563eb; color: #2563eb; }
.chip:disabled { opacity: .5; cursor: not-allowed; }
.chip-q { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.chip-tag { font-size: 11px; padding: 1px 8px; border-radius: 99px; background: #ecfdf5; color: #059669; flex-shrink: 0; }
.chip-tag.refuse { background: #fffbeb; color: #b45309; }

.sql-loading { display: flex; gap: 18px; background: #fff; border: 1px solid #e5e7eb; border-radius: 8px; padding: 12px 16px; }
.stage { display: flex; align-items: center; gap: 6px; font-size: 13px; color: #9ca3af; }
.stage .dot { width: 8px; height: 8px; border-radius: 50%; background: #d1d5db; }
.stage.done { color: #059669; }
.stage.done .dot { background: #059669; }
.stage.active { color: #2563eb; font-weight: 600; }
.stage.active .dot { background: #2563eb; animation: pulse 1s infinite; }
@keyframes pulse { 50% { opacity: .3; } }

.sql-success { display: flex; flex-direction: column; gap: 10px; }
.meta-row { display: flex; gap: 14px; align-items: center; font-size: 13px; color: #6b7280; }
.ok-badge { background: #ecfdf5; color: #059669; font-weight: 600; padding: 2px 10px; border-radius: 99px; font-size: 12px; }
.sql-block { border: 1px solid #e5e7eb; border-radius: 8px; overflow: hidden; background: #fff; }
.sql-head { display: flex; justify-content: space-between; align-items: center; padding: 8px 12px; background: #f8fafc; border-bottom: 1px solid #e5e7eb; font-size: 13px; color: #374151; }
.sql-code { margin: 0; padding: 12px 14px; background: #0f172a; color: #a5f3fc; font-size: 13px; line-height: 1.6; overflow: auto; white-space: pre-wrap; word-break: break-word; }

.sql-refused { background: #fffbeb; border: 1px solid #fcd34d; border-radius: 8px; padding: 14px 16px; color: #92400e; }
.sql-refused .detail { margin: 8px 0; font-size: 14px; font-weight: 600; word-break: break-word; }
.sql-refused .hint { margin: 0; font-size: 12px; color: #b45309; }

.sql-error { display: flex; justify-content: space-between; align-items: center; gap: 10px; background: #fef2f2; border: 1px solid #fca5a5; border-radius: 8px; padding: 12px 16px; color: #b91c1c; font-size: 13px; }

.sql-history h4 { margin: 0 0 8px; font-size: 14px; }
.history-item {
  display: flex; align-items: center; gap: 10px;
  width: 100%;
  border: 1px solid #e5e7eb; border-radius: 8px;
  background: #fff; padding: 8px 12px; margin-bottom: 6px;
  font-size: 13px; text-align: left;
  cursor: pointer;
}
.history-item:hover:not(:disabled) { border-color: #2563eb; }
.history-item:disabled { opacity: .5; cursor: not-allowed; }
.h-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.h-dot.success { background: #059669; }
.h-dot.refused { background: #f59e0b; }
.h-dot.error { background: #dc2626; }
.h-q { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #374151; }
.h-meta { font-size: 12px; color: #9ca3af; flex-shrink: 0; }
</style>
