<script setup lang="ts">
import { ref } from 'vue'
import ResultTable from '../components/ResultTable.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api } from '../api/courses'

const query = ref('Spring AI')
const text1 = ref('春天来了，花开得很美')
const text2 = ref('今天天气晴朗适合出游')
const topK = ref(5)
const results = ref<Record<string, unknown>[]>([])
const similarity = ref('')
const loading = ref(false)
const error = ref('')
const store = ref<'memory' | 'redis'>('memory')

async function add() {
  error.value = ''
  loading.value = true
  try {
    const path = store.value === 'memory' ? '/vector/add' : '/vector/redis/add'
    const res = await api.vector.post(path)
    results.value = [{ 结果: typeof res.data === 'string' ? res.data : JSON.stringify(res.data) }]
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}

async function search() {
  error.value = ''
  loading.value = true
  try {
    const path = store.value === 'memory' ? '/vector/search' : '/vector/redis/search'
    const res = await api.vector.get(path, { params: { query: query.value, topK: topK.value } })
    const data = Array.isArray(res.data) ? res.data : [res.data]
    results.value = data.map((x: unknown) => {
      if (typeof x === 'string') return { 文本: x }
      const o = x as Record<string, unknown>
      return { 文本: o.text ?? o.content ?? o.document ?? JSON.stringify(x), 相似度: o.score ?? o.similarity ?? '' }
    })
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}

async function calcSimilarity() {
  error.value = ''
  loading.value = true
  try {
    const res = await api.vector.get('/vector/similarity', { params: { text1: text1.value, text2: text2.value } })
    similarity.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data)
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
</script>

<template>
  <div class="view">
    <p class="tip">课程9 演示文本向量写入与相似度检索。内存版开箱即用；Redis 版需 Redis Stack，且先写入再检索。</p>
    <div class="mode-row">
      <button class="tab" :class="{ active: store === 'memory' }" @click="store = 'memory'">内存版</button>
      <button class="tab" :class="{ active: store === 'redis' }" @click="store = 'redis'">Redis 版</button>
    </div>
    <div class="input-row">
      <input v-model="query" placeholder="检索关键词" />
      <label>topK <input v-model.number="topK" type="number" min="1" max="20" class="small-input" /></label>
      <button class="btn primary" :disabled="loading" @click="search">检索</button>
      <button class="btn" :disabled="loading" @click="add">写入示例文档</button>
    </div>
    <ResultTable :rows="results" />
    <div class="divider" />
    <h4>文本相似度验证（余弦）</h4>
    <div class="input-row">
      <input v-model="text1" placeholder="文本1" />
      <input v-model="text2" placeholder="文本2" />
      <button class="btn" :disabled="loading" @click="calcSimilarity">计算相似度</button>
    </div>
    <pre v-if="similarity" class="result-json">余弦相似度：{{ similarity }}</pre>
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
