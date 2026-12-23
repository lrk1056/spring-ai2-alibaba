<script setup lang="ts">
import { ref } from 'vue'
import { api } from '../../api/courses'
import { EVIDENCE_TYPES, type VectorSearchResult } from './types'

const emit = defineEmits<{
  (e: 'toast', message: string, type?: 'success' | 'error' | 'warn'): void
}>()

const SAMPLES = ['订单金额和用户城市', '销量口径']

const query = ref('')
const searchType = ref('')
const topK = ref(4)
const searching = ref(false)
const results = ref<VectorSearchResult[] | null>(null)
const error = ref('')

function pickSample(text: string) {
  query.value = text
  runSearch()
}

async function runSearch() {
  const q = query.value.trim()
  if (!q) {
    emit('toast', '先输入检索内容', 'warn')
    return
  }
  if (searching.value) return
  searching.value = true
  error.value = ''
  try {
    const res = await api.nl2sql.post<VectorSearchResult[]>('/nl2sql/vector/search', {
      query: q,
      topK: Math.max(1, Math.min(10, Number(topK.value) || 4)),
      vectorType: searchType.value
    })
    results.value = res.data
  } catch (e) {
    results.value = null
    error.value = (e as Error).message
  } finally {
    searching.value = false
  }
}

function typeMeta(item: VectorSearchResult) {
  const metadata = item.metadata || {}
  if (metadata.vectorType === 'schema') {
    return { label: '表结构', cls: 'schema', title: String(metadata.tableName || item.id) }
  }
  const meta = EVIDENCE_TYPES[String(metadata.evidenceType || '')] || { label: '业务知识', cls: 'term' }
  return { label: meta.label, cls: meta.cls, title: String(metadata.title || '业务知识') }
}

function scoreWidth(score?: number | null) {
  if (typeof score !== 'number') return 0
  return Math.max(4, Math.min(100, Math.round(score * 100)))
}
</script>

<template>
  <section class="card search-card">
    <div class="card-head">
      <div>
        <h4>检索测试</h4>
        <p class="hint">
          用问题语义找表结构和业务知识，观察过滤条件与 topK 的效果。
          <code class="ep">POST /nl2sql/vector/search</code>
        </p>
      </div>
    </div>

    <div class="search-bar">
      <input
        v-model="query"
        placeholder="输入问题或关键词，例如：订单金额和用户城市"
        @keydown.enter.prevent="runSearch"
      />
      <div class="seg">
        <button class="seg-btn" :class="{ active: searchType === '' }" type="button" @click="searchType = ''">全部</button>
        <button class="seg-btn" :class="{ active: searchType === 'schema' }" type="button" @click="searchType = 'schema'">表结构</button>
        <button class="seg-btn" :class="{ active: searchType === 'evidence' }" type="button" @click="searchType = 'evidence'">业务知识</button>
      </div>
      <label class="topk">TopK <input v-model.number="topK" type="number" min="1" max="10" /></label>
      <button class="btn primary small" type="button" :disabled="searching" @click="runSearch">
        {{ searching ? '检索中…' : '检索' }}
      </button>
    </div>

    <div class="chips">
      <button v-for="sample in SAMPLES" :key="sample" class="chip" type="button" @click="pickSample(sample)">
        {{ sample }}
      </button>
    </div>

    <!-- 加载骨架 -->
    <template v-if="searching">
      <div class="skeleton"></div>
      <div class="skeleton"></div>
      <div class="skeleton"></div>
    </template>

    <!-- 请求失败 -->
    <div v-else-if="error" class="empty-error">检索失败：{{ error }}</div>

    <!-- 未检索 -->
    <p v-else-if="results === null" class="empty-small">输入检索词后点击「检索」，或先到「知识库」初始化表结构。</p>

    <!-- 无结果 -->
    <div v-else-if="!results.length" class="empty">
      没有命中任何文档。请先在知识库初始化表结构或录入业务知识，也可以换一个说法。
    </div>

    <!-- 结果列表 -->
    <template v-else>
      <div v-for="(item, index) in results" :key="item.id" class="result-item">
        <div class="result-top">
          <span class="rank">{{ index + 1 }}</span>
          <span class="tag" :class="typeMeta(item).cls">{{ typeMeta(item).label }}</span>
          <strong class="result-title">{{ typeMeta(item).title }}</strong>
          <span class="score-bar"><i :style="{ width: scoreWidth(item.score) + '%' }"></i></span>
          <span class="score-num">{{ typeof item.score === 'number' ? item.score.toFixed(4) : '-' }}</span>
        </div>
        <p class="result-text">{{ item.text }}</p>
        <div class="result-id">{{ item.id }}</div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 16px 18px; }
.card-head { margin-bottom: 12px; }
.card-head h4 { margin: 0; font-size: 15px; }
.hint { margin: 4px 0 0; font-size: 12px; color: #94a3b8; }
.ep { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 10.5px; color: #64748b; background: #f1f5f9; border-radius: 4px; padding: 1px 5px; white-space: nowrap; }

.search-bar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.search-bar > input {
  flex: 1; min-width: 220px; padding: 8px 10px; border: 1px solid #d1d5db; border-radius: 7px;
  font-family: inherit; font-size: 13px; outline: none; box-sizing: border-box;
}
.search-bar > input:focus { border-color: #2563eb; box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12); }
.seg { display: inline-flex; background: #eef2f9; border-radius: 9px; padding: 3px; gap: 2px; }
.seg-btn {
  border: none; background: transparent; color: #5b6b82; border-radius: 7px;
  padding: 5px 10px; font-size: 12px; cursor: pointer;
}
.seg-btn.active { background: #fff; color: #2563eb; font-weight: 600; box-shadow: 0 1px 2px rgba(37, 99, 235, 0.12); }
.topk { display: flex; align-items: center; gap: 6px; font-size: 12px; color: #94a3b8; white-space: nowrap; }
.topk input { width: 60px; padding: 6px 8px; border: 1px solid #d1d5db; border-radius: 6px; font-size: 12px; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.chip {
  border: 1px solid #dbe6f8; background: #f7faff; color: #3a5b9c; border-radius: 999px;
  padding: 4px 12px; font-size: 12px; cursor: pointer;
}
.chip:hover { background: #eaf1ff; border-color: #b9d0ff; color: #2563eb; }

.skeleton {
  height: 60px; border-radius: 10px; margin-top: 12px;
  background: linear-gradient(90deg, #eef3fb 25%, #f7faff 37%, #eef3fb 63%);
  background-size: 400% 100%;
  animation: shimmer 1.3s ease infinite;
}
@keyframes shimmer { 0% { background-position: 100% 0; } 100% { background-position: 0 0; } }
.empty-small { margin: 16px 0 0; font-size: 12.5px; color: #94a3b8; }
.empty-error { margin-top: 16px; padding: 16px; text-align: center; font-size: 13px; color: #dc2626; background: #fef2f2; border-radius: 8px; }

.result-item { margin-top: 12px; padding: 13px 15px; border: 1px solid #e5e7eb; border-radius: 10px; background: #fbfdff; }
.result-top { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.rank {
  width: 20px; height: 20px; border-radius: 6px; background: #eaf1ff; color: #2563eb;
  font-size: 11.5px; font-weight: 700; display: grid; place-items: center;
}
.tag { padding: 1px 7px; border-radius: 4px; font-size: 11px; font-weight: 600; white-space: nowrap; }
.tag.schema { color: #1f5eff; background: #e8efff; }
.tag.term { color: #1f5eff; background: #e8efff; }
.tag.metric { color: #6b3fd6; background: #f1ebff; }
.tag.rule { color: #a86400; background: #fff2dc; }
.tag.sql { color: #0b7a75; background: #e2f6f4; }
.result-title { flex: 1; font-size: 12.5px; color: #1f2937; }
.score-bar { flex: 0 0 110px; height: 5px; border-radius: 3px; background: #e6eefc; overflow: hidden; }
.score-bar i { display: block; height: 100%; background: linear-gradient(90deg, #79a4ff, #2563eb); border-radius: 3px; }
.score-num { font-size: 11.5px; color: #94a3b8; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.result-text { margin: 9px 0 0; font-size: 12.5px; color: #475569; line-height: 1.75; white-space: pre-wrap; word-break: break-word; max-height: 160px; overflow: auto; }
.result-id { margin-top: 7px; font-size: 11px; color: #9aa9be; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
</style>
