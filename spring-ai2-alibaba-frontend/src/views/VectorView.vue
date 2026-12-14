<script setup lang="ts">
import { computed, ref } from 'vue'
import ResultTable from '../components/ResultTable.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api } from '../api/courses'

const query = ref('Spring AI')
const text1 = ref('春天来了，花开得很美')
const text2 = ref('今天天气晴朗适合出游')
const topK = ref(5)
const results = ref<Record<string, unknown>[]>([])
const similarity = ref('')
const notice = ref('')
const loading = ref(false)
const error = ref('')
const store = ref<'memory' | 'redis'>('memory')

const addPath = computed(() => (store.value === 'memory' ? '/vector/add' : '/vector/redis/add'))
const searchPath = computed(() => (store.value === 'memory' ? '/vector/search' : '/vector/redis/search'))
const storeLabel = computed(() => (store.value === 'memory' ? '内存向量库' : 'Redis 向量库'))

function switchStore(next: 'memory' | 'redis') {
  if (store.value === next) return
  store.value = next
  // 两个向量库互相独立，切换后清空上一次的结果，避免误读
  results.value = []
  notice.value = ''
}

async function add() {
  error.value = ''
  loading.value = true
  try {
    const res = await api.vector.post(addPath.value)
    const count = typeof res.data === 'number' ? res.data : String(res.data)
    notice.value = `已向${storeLabel.value}写入 ${count} 条演示文档，可以继续检索。`
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}

async function search() {
  error.value = ''
  loading.value = true
  notice.value = ''
  try {
    const res = await api.vector.get(searchPath.value, { params: { query: query.value, topK: topK.value } })
    const data = Array.isArray(res.data) ? res.data : [res.data]
    results.value = data.map((x: unknown) => {
      if (typeof x === 'string') return { 文本: x }
      const o = x as Record<string, unknown>
      const score = o.score ?? o.similarity
      return {
        文本: o.text ?? o.content ?? o.document ?? JSON.stringify(x),
        相似度: typeof score === 'number' ? score.toFixed(4) : score ?? ''
      }
    })
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}

async function calcSimilarity() {
  error.value = ''
  loading.value = true
  try {
    const res = await api.vector.get('/vector/similarity', { params: { text1: text1.value, text2: text2.value } })
    similarity.value = typeof res.data === 'string' ? res.data : String(res.data)
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
</script>

<template>
  <div class="view">
    <p class="tip">课程9 演示文本向量写入与相似度检索。内存版开箱即用；Redis 版需 Redis Stack，且必须先写入再检索。</p>

    <section class="card">
      <div class="card-head">
        <div>
          <h4>向量写入与检索</h4>
          <p class="hint">先写入演示文档，再用关键词检索最相近的片段；当前操作的是{{ storeLabel }}。</p>
        </div>
        <div class="mode-row">
          <button class="tab" :class="{ active: store === 'memory' }" @click="switchStore('memory')">内存版</button>
          <button class="tab" :class="{ active: store === 'redis' }" @click="switchStore('redis')">Redis 版</button>
        </div>
      </div>

      <div class="fields">
        <label class="field">
          <span>检索关键词</span>
          <input v-model="query" placeholder="例如：Spring AI" />
        </label>
        <label class="field">
          <span>返回条数 topK</span>
          <input v-model.number="topK" type="number" min="1" max="20" />
        </label>
      </div>

      <div class="actions">
        <button class="action" :disabled="loading" @click="add">
          <span class="action-title">① 写入演示文档</span>
          <span class="action-sub">POST {{ addPath }}</span>
        </button>
        <button class="action primary" :disabled="loading" @click="search">
          <span class="action-title">② 检索相似文本</span>
          <span class="action-sub">GET {{ searchPath }}</span>
        </button>
      </div>

      <p v-if="notice" class="notice">{{ notice }}</p>

      <h5 class="result-head">检索结果<span v-if="results.length">共 {{ results.length }} 条</span></h5>
      <ResultTable :rows="results" />
    </section>

    <section class="card">
      <div class="card-head">
        <div>
          <h4>文本相似度验证（余弦）</h4>
          <p class="hint">两段文本分别转成向量后计算夹角余弦，取值越接近 1 表示语义越相近。</p>
        </div>
      </div>

      <div class="fields fields-similarity">
        <label class="field">
          <span>文本 A</span>
          <input v-model="text1" placeholder="第一段文本" />
        </label>
        <label class="field">
          <span>文本 B</span>
          <input v-model="text2" placeholder="第二段文本" />
        </label>
      </div>

      <div class="actions">
        <button class="action primary" :disabled="loading" @click="calcSimilarity">
          <span class="action-title">计算余弦相似度</span>
          <span class="action-sub">GET /vector/similarity</span>
        </button>
      </div>

      <pre v-if="similarity" class="result-json similarity-result">余弦相似度：{{ similarity }}</pre>
    </section>

    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>

<style scoped>
.card {
  background: #fff; border: 1px solid #e5e7eb; border-radius: 10px;
  padding: 18px 20px; margin-bottom: 16px;
}
.card-head {
  display: flex; align-items: flex-start; justify-content: space-between;
  gap: 12px; flex-wrap: wrap; margin-bottom: 14px;
}
.card-head h4 { margin: 0 0 4px; font-size: 15px; }
.hint { margin: 0; color: #6b7280; font-size: 12px; line-height: 1.6; }
.card-head .mode-row { margin: 0; }

.fields {
  display: grid; grid-template-columns: minmax(240px, 1fr) 160px;
  gap: 12px; margin-bottom: 14px;
}
.fields-similarity { grid-template-columns: 1fr 1fr; }
@media (max-width: 720px) {
  .fields, .fields-similarity { grid-template-columns: 1fr; }
}
.field { display: flex; flex-direction: column; gap: 6px; }
.field > span { font-size: 12px; color: #4b5563; }
.field input {
  width: 100%; box-sizing: border-box; border: 1px solid #d1d5db; border-radius: 6px;
  padding: 8px 10px; font-size: 13px; font-family: inherit; background: #fff;
}
.field input:focus { outline: none; border-color: #2563eb; box-shadow: 0 0 0 2px #dbeafe; }

.actions { display: flex; gap: 10px; flex-wrap: wrap; }
.action {
  display: flex; flex-direction: column; align-items: flex-start; gap: 2px;
  min-width: 200px; padding: 9px 14px; border: 1px solid #d1d5db; border-radius: 8px;
  background: #fff; cursor: pointer; text-align: left;
}
.action:hover:not(:disabled) { background: #f9fafb; border-color: #93c5fd; }
.action:disabled { opacity: .55; cursor: not-allowed; }
.action-title { font-size: 13px; font-weight: 600; color: #111827; }
.action-sub {
  font-size: 11px; color: #6b7280;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}
.action.primary { background: #2563eb; border-color: #2563eb; }
.action.primary .action-title { color: #fff; }
.action.primary .action-sub { color: #dbeafe; }
.action.primary:hover:not(:disabled) { background: #1d4ed8; border-color: #1d4ed8; }

.notice {
  margin: 14px 0 0; padding: 8px 10px; border-radius: 6px; font-size: 12px;
  color: #047857; background: #ecfdf5; border: 1px solid #a7f3d0;
}
.result-head { margin: 16px 0 8px; font-size: 13px; color: #374151; font-weight: 600; }
.result-head span { margin-left: 8px; color: #6b7280; font-weight: 400; }
.similarity-result { margin-top: 14px; }
</style>
