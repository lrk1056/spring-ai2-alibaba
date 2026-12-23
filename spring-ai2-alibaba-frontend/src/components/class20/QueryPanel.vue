<script setup lang="ts">
import { computed, ref } from 'vue'
import { api } from '../../api/courses'
import ResultTable from '../ResultTable.vue'
import type { HistoryEntry, Nl2SqlMode, Nl2SqlResult } from './types'

const props = defineProps<{ ready: boolean }>()
const emit = defineEmits<{
  (e: 'toast', message: string, type?: 'success' | 'error' | 'warn'): void
}>()

const HISTORY_KEY = 'nl2sql-history-v1'
const EXAMPLES = [
  '最近 30 天销量最高的 5 个商品是什么？',
  '各城市的已完成订单总金额，按金额从高到低排序',
  '库存低于 150 的在售商品有哪些？',
  '每个分类的商品平均价格是多少？'
]

const question = ref('')
const mode = ref<Nl2SqlMode>('simple')
const asking = ref(false)
const result = ref<Nl2SqlResult | null>(null)
const error = ref('')
const lastQuestion = ref('')
const history = ref<HistoryEntry[]>(loadHistory())

const loadingTitle = computed(() =>
  mode.value === 'chat' ? 'Graph 编排节点执行中…' : '正在生成并执行 SQL…'
)

function loadHistory(): HistoryEntry[] {
  try {
    const raw = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]')
    return Array.isArray(raw) ? raw.slice(0, 10) : []
  } catch {
    return []
  }
}

function saveHistory() {
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(history.value))
  } catch {
    /* localStorage 不可用时忽略 */
  }
}

function formatClock(millis: number): string {
  const d = new Date(millis)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

function pushHistory(entry: Omit<HistoryEntry, 'at'>) {
  history.value.unshift({ ...entry, at: Date.now() })
  history.value = history.value.slice(0, 10)
  saveHistory()
}

/** 发起查询：不传参时使用输入框内容与当前模式 */
async function ask(text?: string, runMode?: Nl2SqlMode) {
  const q = (text ?? question.value).trim()
  if (!q) {
    emit('toast', '先输入一个问题', 'warn')
    return
  }
  if (asking.value) return
  if (!props.ready) {
    emit('toast', '向量库还没有表结构，结果可能不准确', 'warn')
  }
  if (runMode) mode.value = runMode
  question.value = q
  lastQuestion.value = q
  asking.value = true
  error.value = ''

  try {
    const url = mode.value === 'chat' ? '/nl2sql/chat' : '/nl2sql/simple'
    // 后端直接把 question 作为方法入参（@RequestParam），这里用 query 参数传递
    const res = await api.nl2sql.post<Nl2SqlResult>(url, null, { params: { question: q } })
    result.value = res.data
    pushHistory({ question: q, mode: mode.value, rows: res.data.rowCount, ok: true })
  } catch (e) {
    result.value = null
    error.value = (e as Error).message
    pushHistory({ question: q, mode: mode.value, ok: false })
  } finally {
    asking.value = false
  }
}

function onKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    ask()
  }
}

function pickExample(text: string) {
  question.value = text
  ask(text)
}

function rerun() {
  if (lastQuestion.value) ask(lastQuestion.value, mode.value)
}

async function copySql() {
  const sql = result.value?.sql || ''
  if (!sql) return
  try {
    await navigator.clipboard.writeText(sql)
  } catch {
    const area = document.createElement('textarea')
    area.value = sql
    document.body.appendChild(area)
    area.select()
    document.execCommand('copy')
    area.remove()
  }
  emit('toast', 'SQL 已复制到剪贴板', 'success')
}

function clearHistory() {
  history.value = []
  saveHistory()
  emit('toast', '查询记录已清空', 'success')
}
</script>

<template>
  <div class="qa-layout">
    <div class="qa-main">
      <!-- 提问区 -->
      <section class="card">
        <label class="field-label" for="nl2sql-question">用自然语言描述你想查的数据</label>
        <textarea
          id="nl2sql-question"
          v-model="question"
          :disabled="asking"
          placeholder="例如：最近 30 天销量最高的 5 个商品是什么？"
          @keydown="onKeydown"
        ></textarea>
        <div class="composer-bar">
          <div class="seg">
            <button
              class="seg-btn"
              :class="{ active: mode === 'simple' }"
              type="button"
              @click="mode = 'simple'"
            >
              顺序链路 <small>一个方法串到底</small>
            </button>
            <button
              class="seg-btn"
              :class="{ active: mode === 'chat' }"
              type="button"
              @click="mode = 'chat'"
            >
              Graph 编排 <small>节点 + 条件边</small>
            </button>
          </div>
          <button class="btn primary" type="button" :disabled="asking" @click="ask()">
            {{ asking ? '查询中…' : '生成并查询' }}
          </button>
        </div>
        <div class="chips">
          <button
            v-for="example in EXAMPLES"
            :key="example"
            class="chip"
            type="button"
            :disabled="asking"
            @click="pickExample(example)"
          >
            {{ example }}
          </button>
        </div>
        <p class="endpoint-line">
          顺序链路 <code>POST /nl2sql/simple</code> · 图编排 <code>POST /nl2sql/chat</code> · Ctrl/Cmd + Enter 提交
        </p>
      </section>

      <!-- 加载中 -->
      <section v-if="asking" class="card loading-card">
        <span class="spinner"></span>
        <div>
          <strong>{{ loadingTitle }}</strong>
          <p class="hint">召回相关表结构 → 模型生成 SELECT → 执行查询 → 解读结果</p>
        </div>
      </section>

      <!-- 失败 -->
      <section v-if="error && !asking" class="card error-card">
        <strong>查询失败</strong>
        <p>{{ error }}</p>
        <button v-if="lastQuestion" class="btn small" type="button" @click="rerun">重试</button>
      </section>

      <!-- 结果 -->
      <section v-if="result && !asking" class="card">
        <div class="result-head">
          <div>
            <h4>查询结果</h4>
            <span class="result-meta">
              {{ mode === 'chat' ? 'Graph 编排' : '顺序链路' }} · {{ result.rowCount }} 行 · {{ result.elapsedMs }} ms
            </span>
          </div>
          <div class="result-actions">
            <button class="btn small" type="button" @click="rerun">重新运行</button>
            <button class="btn small" type="button" @click="copySql">复制 SQL</button>
          </div>
        </div>
        <div class="answer">{{ result.answer || '（无结论）' }}</div>
        <div class="sql-wrap">
          <pre>{{ result.sql }}</pre>
          <button class="copy-fab" type="button" @click="copySql">复制</button>
        </div>
        <div class="table-wrap">
          <ResultTable :rows="result.rows" :columns="result.columns" />
        </div>
      </section>

      <!-- 空状态占位，保持页面稳定 -->
      <section v-if="!result && !error && !asking" class="card idle-card">
        <strong>还没有查询结果</strong>
        <p class="hint">先在「知识库」完成表结构入库，再输入问题或点上方示例问题。</p>
      </section>
    </div>

    <!-- 右侧：最近查询 -->
    <aside class="qa-side">
      <section class="card">
        <div class="side-head">
          <h4>最近查询</h4>
          <button class="link-btn" type="button" @click="clearHistory">清空</button>
        </div>
        <p v-if="!history.length" class="empty-small">还没有查询记录，问一句试试。</p>
        <button
          v-for="(item, index) in history"
          :key="index"
          class="history-item"
          type="button"
          @click="ask(item.question, item.mode)"
        >
          <span class="hq">{{ item.question }}</span>
          <span class="hmeta">
            <span class="mini-tag">{{ item.mode === 'chat' ? 'Graph' : '顺序' }}</span>
            <span v-if="item.ok" class="mini-tag">{{ item.rows }} 行</span>
            <span v-else class="mini-tag err">失败</span>
            <span>{{ formatClock(item.at) }}</span>
          </span>
        </button>
      </section>
      <section class="card tip-card">
        <strong>怎么对比两条链路</strong>
        <p>同一个问题先点「顺序链路」再点「Graph 编排」，返回结构完全一致，差别只在执行方式。</p>
      </section>
    </aside>
  </div>
</template>

<style scoped>
.qa-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 260px;
  gap: 16px;
  align-items: start;
}
.qa-main { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
.card {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 16px 18px;
}
.field-label { display: block; font-size: 12px; color: #64748b; margin-bottom: 6px; }
textarea {
  width: 100%;
  min-height: 84px;
  padding: 9px 11px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  font-family: inherit;
  font-size: 13.5px;
  line-height: 1.65;
  resize: vertical;
  outline: none;
  box-sizing: border-box;
}
textarea:focus { border-color: #2563eb; box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12); }
.composer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
  flex-wrap: wrap;
}
.seg { display: inline-flex; background: #eef2f9; border-radius: 9px; padding: 3px; gap: 2px; }
.seg-btn {
  border: none;
  background: transparent;
  color: #5b6b82;
  border-radius: 7px;
  padding: 5px 11px;
  font-size: 12.5px;
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
}
.seg-btn small { color: #94a3b8; font-size: 11px; }
.seg-btn.active { background: #fff; color: #2563eb; font-weight: 600; box-shadow: 0 1px 2px rgba(37, 99, 235, 0.12); }
.seg-btn.active small { color: #6c8ed9; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.chip {
  border: 1px solid #dbe6f8;
  background: #f7faff;
  color: #3a5b9c;
  border-radius: 999px;
  padding: 4px 12px;
  font-size: 12px;
  cursor: pointer;
}
.chip:hover:not(:disabled) { background: #eaf1ff; border-color: #b9d0ff; color: #2563eb; }
.endpoint-line { margin: 12px 0 0; font-size: 11.5px; color: #94a3b8; }
.endpoint-line code { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; color: #64748b; background: #f1f5f9; border-radius: 4px; padding: 1px 5px; }

.loading-card { display: flex; align-items: center; gap: 14px; }
.loading-card strong { font-size: 14px; }
.spinner {
  width: 20px; height: 20px; border-radius: 50%; flex: none;
  border: 2.5px solid #cfe0ff; border-top-color: #2563eb;
  animation: spin 0.8s linear infinite;
}
@keyframes spin { to { transform: rotate(360deg); } }
.hint { margin: 4px 0 0; font-size: 12px; color: #94a3b8; }

.error-card { border-color: #fecaca; background: #fff7f7; }
.error-card strong { color: #b91c1c; font-size: 14px; }
.error-card p { margin: 4px 0 10px; font-size: 12.5px; color: #8f3a3a; word-break: break-word; }

.result-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.result-head h4 { margin: 0; font-size: 15px; }
.result-meta { color: #94a3b8; font-size: 12px; }
.result-actions { display: flex; gap: 8px; }
.answer {
  padding: 12px 14px;
  background: #f2f7ff;
  border-left: 3px solid #2563eb;
  border-radius: 6px;
  font-size: 14px;
  line-height: 1.75;
  white-space: pre-wrap;
}
.sql-wrap { position: relative; margin-top: 12px; }
.sql-wrap pre {
  margin: 0;
  padding: 14px 56px 14px 14px;
  background: #0f1b2d;
  color: #d5e5ff;
  border-radius: 8px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12.5px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 220px;
  overflow: auto;
}
.copy-fab {
  position: absolute; top: 8px; right: 8px;
  padding: 3px 9px; border-radius: 6px; border: none;
  background: #26395a; color: #cfe0ff; font-size: 11.5px; cursor: pointer;
}
.copy-fab:hover { background: #34507c; }
.table-wrap { margin-top: 12px; max-height: 380px; overflow: auto; }
.idle-card strong { font-size: 14px; }

.qa-side { display: flex; flex-direction: column; gap: 14px; }
.side-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 4px; }
.side-head h4 { margin: 0; font-size: 14px; }
.link-btn { border: none; background: none; padding: 0; color: #94a3b8; font-size: 12px; cursor: pointer; }
.link-btn:hover { color: #2563eb; text-decoration: underline; }
.empty-small { margin: 8px 0 0; font-size: 12.5px; color: #94a3b8; }
.history-item {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 9px 0;
  border: none;
  border-bottom: 1px solid #f1f5f9;
  background: none;
  text-align: left;
  cursor: pointer;
}
.history-item:last-child { border-bottom: none; padding-bottom: 0; }
.hq { font-size: 12.5px; line-height: 1.5; color: #334155; }
.history-item:hover .hq { color: #2563eb; }
.hmeta { display: flex; align-items: center; gap: 6px; color: #94a3b8; font-size: 11px; }
.mini-tag { padding: 1px 6px; border-radius: 4px; background: #eef3fb; color: #5b6b82; font-size: 11px; }
.mini-tag.err { background: #fdecec; color: #d64545; }
.tip-card strong { display: block; font-size: 12.5px; color: #475569; margin-bottom: 4px; }
.tip-card p { margin: 0; font-size: 12px; color: #94a3b8; line-height: 1.8; }

@media (max-width: 1100px) {
  .qa-layout { grid-template-columns: 1fr; }
}
</style>
