<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/courses'

interface IngestFile {
  file: string
  type: string
  bytes: number
  chunks: number
}

interface IngestResult {
  message: string
  totalFiles: number
  totalChunks: number
  files: IngestFile[]
  latencyMs: number
}

interface Meta {
  ready: boolean
  chatModel: string
  embeddingModel: string
  vectorStore: string
  indexName: string
  lastIngest: IngestResult | null
}

interface Chunk {
  id: string
  source: string
  fileType: string
  chunkIndex: number | null
  score: number | null
  text: string
}

interface RetrieveResult {
  query: string
  topK: number
  threshold: number
  chunks: Chunk[]
  latencyMs: number
}

interface RagAnswer {
  question: string
  answer: string
  references: Chunk[]
  latencyMs: number
}

const meta = ref<Meta | null>(null)
const ingestResult = ref<IngestResult | null>(null)
const retrieving = ref(false)
const asking = ref(false)
const ingesting = ref(false)
const error = ref('')
const activeTab = ref<'retrieve' | 'ask' | 'prompt'>('retrieve')
const systemPrompt = ref('')
const promptLoading = ref(false)

const query = ref('RAG 的完整流程是什么？')
const topK = ref(4)
const threshold = ref(0.35)
const retrieveResult = ref<RetrieveResult | null>(null)

const question = ref('Java 21 有哪些主要新特性？')
const answer = ref<RagAnswer | null>(null)

const ready = computed(() => meta.value?.ready === true)

function errorText(err: unknown): string {
  const e = err as { response?: { data?: { message?: string } }; message?: string }
  return e.response?.data?.message || e.message || '请求失败'
}

async function loadMeta() {
  try {
    const { data } = await api.simpleRag.get<Meta>('/simple-rag/meta')
    meta.value = data
    ingestResult.value = data.lastIngest
  } catch (err) {
    error.value = `无法读取课程 13 状态：${errorText(err)}`
  }
}

async function loadPrompt() {
  promptLoading.value = true
  try {
    const { data } = await api.simpleRag.get<string>('/simple-rag/prompt')
    systemPrompt.value = data
  } catch (err) {
    error.value = `系统提示词读取失败：${errorText(err)}`
  } finally {
    promptLoading.value = false
  }
}

async function loadDocuments() {
  ingesting.value = true
  error.value = ''
  try {
    const { data } = await api.simpleRag.post<IngestResult>('/simple-rag/documents/ingest')
    ingestResult.value = data
    retrieveResult.value = null
    answer.value = null
    await loadMeta()
  } catch (err) {
    error.value = `文档加载失败：${errorText(err)}`
  } finally {
    ingesting.value = false
  }
}

async function search() {
  if (!query.value.trim()) return
  retrieving.value = true
  error.value = ''
  try {
    const { data } = await api.simpleRag.post<RetrieveResult>('/simple-rag/retrieve', {
      query: query.value,
      topK: topK.value,
      threshold: threshold.value
    })
    retrieveResult.value = data
  } catch (err) {
    error.value = `检索失败：${errorText(err)}`
  } finally {
    retrieving.value = false
  }
}

async function ask() {
  if (!question.value.trim()) return
  asking.value = true
  error.value = ''
  // 新一轮问答开始前清空上一轮答案和命中片段
  answer.value = null
  try {
    const { data } = await api.simpleRag.post<RagAnswer>('/simple-rag/ask', {
      question: question.value,
      topK: topK.value,
      threshold: threshold.value
    })
    answer.value = data
  } catch (err) {
    error.value = `问答失败：${errorText(err)}`
  } finally {
    asking.value = false
  }
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function scoreText(score: number | null): string {
  return score == null ? '—' : `${(score * 100).toFixed(1)}%`
}

onMounted(() => {
  loadMeta()
  loadPrompt()
})
</script>

<template>
  <div class="simple-rag-page">
    <section class="hero">
      <div>
        <p class="eyebrow">COURSE 13 · SIMPLE RAG</p>
        <h3>Redis 向量库 · 多格式文档 · 可溯源问答</h3>
        <p class="lead">
          把 MD / PDF / DOCX / TXT 解析成片段，写入 Redis 向量索引；检索时先召回相关片段，再由 <code>QuestionAnswerAdvisor</code> 交给 qwen-plus 回答。
        </p>
      </div>
      <div class="status-stack">
        <span class="status-pill" :class="ready ? 'ok' : 'warn'">
          {{ ready ? '模型已配置' : '缺少 AI_DASHSCOPE_API_KEY' }}
        </span>
        <span v-if="meta" class="status-line">{{ meta.vectorStore }} · {{ meta.indexName }}</span>
      </div>
    </section>

    <div class="pipeline" aria-label="Simple RAG 流程">
      <span>解析</span><i>→</i><span>分块</span><i>→</i><span>Embedding</span><i>→</i>
      <span>Redis</span><i>→</i><span>Retrieve</span><i>→</i><span>qwen-plus</span>
    </div>

    <div v-if="error" class="error-tip">
      <span>{{ error }}</span>
      <button type="button" @click="error = ''">×</button>
    </div>

    <div class="two-column">
      <section class="panel kb-panel">
      <div class="panel-head">
        <div>
          <span class="step">01</span>
          <h4>加载示例知识库</h4>
        </div>
        <button class="btn primary" :disabled="ingesting || !ready" @click="loadDocuments">
          {{ ingesting ? '解析并写入中…' : '加载 docs 示例' }}
        </button>
      </div>
      <p class="hint">
        读取 <code>classpath:docs/*</code>，按约 400 tokens 分块，每 10 条一批调用 Embedding。
        片段 ID 稳定，重复加载会覆盖而不是追加。
      </p>

      <div v-if="meta" class="model-grid">
        <div><span>聊天模型</span><strong>{{ meta.chatModel }}</strong></div>
        <div><span>嵌入模型</span><strong>{{ meta.embeddingModel }}</strong></div>
        <div><span>向量维度</span><strong>1024</strong></div>
      </div>

      <div v-if="ingestResult" class="ingest-box">
        <div class="ingest-summary">
          <strong>{{ ingestResult.message }}</strong>
          <span>{{ ingestResult.totalFiles }} 个文件 / {{ ingestResult.totalChunks }} 个片段 / {{ ingestResult.latencyMs }} ms</span>
        </div>
        <ul class="file-list">
          <li v-for="file in ingestResult.files" :key="file.file">
            <span class="file-type">{{ file.type || '?' }}</span>
            <span class="file-name">{{ file.file }}</span>
            <span class="file-meta">{{ formatBytes(file.bytes) }} · {{ file.chunks }} 块</span>
          </li>
        </ul>
      </div>
      <div v-else class="empty-state">
        尚未加载文档。配置 Key、启动 Redis Stack 后点击“加载 docs 示例”。
      </div>
    </section>

    <section class="panel result-panel">
      <div class="tab-bar" role="tablist" aria-label="检索与问答">
        <button
          id="tab-retrieve"
          class="tab"
          :class="{ active: activeTab === 'retrieve' }"
          type="button"
          role="tab"
          aria-controls="panel-retrieve"
          :aria-selected="activeTab === 'retrieve'"
          @click="activeTab = 'retrieve'"
        >
          <span class="tab-index">02</span>
          <span class="tab-text">
            <strong>向量检索</strong>
            <small>只召回，不调用聊天模型</small>
          </span>
          <span class="tab-count">{{ retrieveResult ? `${retrieveResult.chunks.length} 条` : '未运行' }}</span>
        </button>
        <button
          id="tab-ask"
          class="tab"
          :class="{ active: activeTab === 'ask' }"
          type="button"
          role="tab"
          aria-controls="panel-ask"
          :aria-selected="activeTab === 'ask'"
          @click="activeTab = 'ask'"
        >
          <span class="tab-index">03</span>
          <span class="tab-text">
            <strong>RAG 问答</strong>
            <small>检索 + qwen-plus 生成答案</small>
          </span>
          <span class="tab-count">{{ answer ? `${answer.references.length} 条引用` : '未运行' }}</span>
        </button>
        <button
          id="tab-prompt"
          class="tab"
          :class="{ active: activeTab === 'prompt' }"
          type="button"
          role="tab"
          aria-controls="panel-prompt"
          :aria-selected="activeTab === 'prompt'"
          @click="activeTab = 'prompt'"
        >
          <span class="tab-index">04</span>
          <span class="tab-text">
            <strong>系统提示词</strong>
            <small>RAG 回答约束</small>
          </span>
          <span class="tab-count">只读</span>
        </button>
      </div>

      <div
        v-show="activeTab === 'retrieve'"
        id="panel-retrieve"
        class="tab-content"
        role="tabpanel"
        aria-labelledby="tab-retrieve"
      >
        <div class="content-head-row">
          <p class="hint">用相似度搜索观察分块与召回质量；Top K 和阈值也用于 RAG 问答。</p>
          <span v-if="retrieveResult" class="latency">{{ retrieveResult.latencyMs }} ms</span>
        </div>

        <label class="field">
          <span>检索问题</span>
          <input v-model="query" type="text" placeholder="例如：RAG 的流程是什么？" @keyup.enter="search" />
        </label>

        <div class="tuning-row">
          <label class="field compact">
            <span>Top K</span>
            <input v-model.number="topK" type="number" min="1" max="10" />
          </label>
          <label class="field compact">
            <span>阈值 {{ threshold.toFixed(2) }}</span>
            <input v-model.number="threshold" type="range" min="0" max="1" step="0.05" />
          </label>
        </div>

        <button class="btn primary" :disabled="retrieving || !ready" @click="search">
          {{ retrieving ? '检索中…' : '执行向量检索' }}
        </button>

        <div v-if="retrieveResult" class="chunk-list">
          <div v-if="retrieveResult.chunks.length === 0" class="empty-state">
            没有片段超过阈值 {{ retrieveResult.threshold }}，请先加载文档或降低阈值。
          </div>
          <article v-for="(chunk, index) in retrieveResult.chunks" :key="chunk.id" class="chunk-card">
            <div class="chunk-head">
              <span>#{{ index + 1 }} · {{ chunk.source }} · 第 {{ (chunk.chunkIndex ?? 0) + 1 }} 块</span>
              <strong>{{ scoreText(chunk.score) }}</strong>
            </div>
            <p>{{ chunk.text }}</p>
          </article>
        </div>
      </div>

      <div
        v-show="activeTab === 'ask'"
        id="panel-ask"
        class="tab-content"
        role="tabpanel"
        aria-labelledby="tab-ask"
      >
        <div class="content-head-row">
          <p class="hint">
            <code>QuestionAnswerAdvisor</code> 自动检索并把命中片段拼进上下文；
            返回值同时带回 references，便于核对答案出处。
          </p>
          <span v-if="answer" class="latency">{{ answer.latencyMs }} ms</span>
        </div>

        <div class="tuning-row">
          <label class="field compact">
            <span>Top K</span>
            <input v-model.number="topK" type="number" min="1" max="10" />
          </label>
          <label class="field compact">
            <span>阈值 {{ threshold.toFixed(2) }}</span>
            <input v-model.number="threshold" type="range" min="0" max="1" step="0.05" />
          </label>
        </div>

        <div class="ask-row">
          <input
            v-model="question"
            type="text"
            placeholder="基于示例文档提问，例如：Java 21 有哪些主要新特性？"
            @keyup.enter="ask"
          />
          <button class="btn primary" :disabled="asking || !ready" @click="ask">
            {{ asking ? '回答中…' : '基于知识库回答' }}
          </button>
        </div>

        <div v-if="asking" class="empty-state loading-state">
          正在检索知识库并生成答案…
        </div>
        <div v-else-if="answer" class="answer-box">
          <div class="answer-column">
            <div class="answer-title">当前结果</div>
            <p class="answer-text">{{ answer.answer }}</p>
          </div>
          <div class="references">
            <div class="references-title">命中片段 · {{ answer.references.length }}</div>
            <article v-for="(ref, index) in answer.references" :key="ref.id" class="reference-card">
              <div class="chunk-head">
                <span>#{{ index + 1 }} · {{ ref.source }} · 第 {{ (ref.chunkIndex ?? 0) + 1 }} 块</span>
                <strong>{{ scoreText(ref.score) }}</strong>
              </div>
              <p>{{ ref.text }}</p>
            </article>
          </div>
        </div>
        <div v-else class="empty-state">先加载文档，再输入问题。答案只依据检索到的课程资料。</div>
      </div>

      <div
        v-show="activeTab === 'prompt'"
        id="panel-prompt"
        class="tab-content"
        role="tabpanel"
        aria-labelledby="tab-prompt"
      >
        <div class="content-head-row">
          <p class="hint">
            对应后端 <code>GET /simple-rag/prompt</code>，用于约束模型只依据检索资料回答。
          </p>
        </div>
        <pre v-if="systemPrompt" class="prompt-text">{{ systemPrompt }}</pre>
        <div v-else-if="promptLoading" class="empty-state loading-state">正在读取系统提示词…</div>
        <div v-else class="empty-state">系统提示词暂时不可用。</div>
      </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.simple-rag-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.hero {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  padding: 22px 24px;
  border-radius: 14px;
  background: linear-gradient(120deg, #0f172a 0%, #1e3a8a 62%, #0e7490 100%);
  color: #e2e8f0;
}
.eyebrow {
  margin: 0 0 8px;
  font-size: 11px;
  letter-spacing: 0.16em;
  color: #67e8f9;
}
.hero h3 {
  margin: 0;
  font-size: 22px;
  color: #fff;
}
.lead {
  max-width: 980px;
  margin: 10px 0 0;
  line-height: 1.7;
  color: #cbd5e1;
  font-size: 13px;
}
.lead code {
  color: #a5f3fc;
}
.status-stack {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  min-width: 210px;
}
.status-pill {
  padding: 5px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
}
.status-pill.ok {
  color: #064e3b;
  background: #a7f3d0;
}
.status-pill.warn {
  color: #7c2d12;
  background: #fed7aa;
}
.status-line {
  font-size: 11px;
  color: #94a3b8;
  text-align: right;
  word-break: break-all;
}
.pipeline {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 14px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #f8fafc;
  font-size: 12px;
  color: #334155;
}
.pipeline span {
  padding: 3px 9px;
  border-radius: 6px;
  background: #fff;
  border: 1px solid #cbd5e1;
}
.pipeline i {
  color: #94a3b8;
  font-style: normal;
}
.two-column {
  display: grid;
  grid-template-columns: minmax(300px, 0.85fr) minmax(0, 1.35fr);
  gap: 16px;
  align-items: start;
}
.kb-panel .model-grid {
  grid-template-columns: 1fr;
  gap: 6px;
}
.kb-panel .model-grid div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.kb-panel .model-grid span {
  margin-bottom: 0;
}
.kb-panel .file-list li {
  grid-template-columns: 36px minmax(0, 1fr);
}
.kb-panel .file-meta {
  grid-column: 2;
}
.result-panel {
  padding-top: 10px;
}
.tab-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding-bottom: 10px;
  margin-bottom: 16px;
  border-bottom: 1px solid #e2e8f0;
}
.tab {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 14px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: transparent;
  color: #64748b;
  cursor: pointer;
  text-align: left;
}
.tab:hover {
  background: #f8fafc;
}
.tab.active {
  border-color: #bfdbfe;
  background: #eff6ff;
  color: #1d4ed8;
  box-shadow: inset 0 -2px #1d4ed8;
}
.tab-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 6px;
  background: #e2e8f0;
  color: #475569;
  font-size: 10px;
  font-weight: 700;
}
.tab.active .tab-index {
  background: #1d4ed8;
  color: #fff;
}
.tab-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.tab-text strong {
  font-size: 13px;
}
.tab-text small {
  font-size: 10px;
  color: #94a3b8;
}
.tab.active .tab-text small {
  color: #60a5fa;
}
.tab-count {
  margin-left: 4px;
  padding: 2px 7px;
  border-radius: 999px;
  background: #f1f5f9;
  color: #94a3b8;
  font-size: 10px;
  white-space: nowrap;
}
.tab.active .tab-count {
  background: #dbeafe;
  color: #1d4ed8;
}
.tab-content {
  padding-top: 2px;
}
.prompt-text {
  margin: 0;
  padding: 16px 18px;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  background: #f8fafc;
  color: #1e293b;
  font-family: 'JetBrains Mono', 'SFMono-Regular', Consolas, monospace;
  font-size: 12px;
  line-height: 1.8;
  white-space: pre-wrap;
  overflow: auto;
}
.content-head-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.content-head-row .hint {
  margin-bottom: 12px;
}
.panel {
  min-width: 0;
  padding: 18px 20px;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}
.panel-head > div {
  display: flex;
  align-items: center;
  gap: 9px;
}
.panel h4 {
  margin: 0;
  font-size: 15px;
  color: #0f172a;
}
.step {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: 7px;
  background: #dbeafe;
  color: #1d4ed8;
  font-size: 11px;
  font-weight: 700;
}
.hint {
  margin: 0 0 12px;
  font-size: 12px;
  line-height: 1.65;
  color: #64748b;
}
.hint code {
  padding: 1px 4px;
  border-radius: 4px;
  background: #f1f5f9;
  color: #0f766e;
}
.btn {
  border: 1px solid #cbd5e1;
  background: #fff;
  color: #334155;
  border-radius: 8px;
  padding: 8px 13px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}
.btn:hover:not(:disabled) {
  border-color: #94a3b8;
}
.btn.primary {
  border-color: #1d4ed8;
  background: #1d4ed8;
  color: #fff;
}
.btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.model-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 12px;
}
.model-grid div {
  padding: 9px 10px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
}
.model-grid span {
  display: block;
  font-size: 10px;
  color: #94a3b8;
  margin-bottom: 3px;
}
.model-grid strong {
  font-size: 12px;
  color: #1e293b;
  word-break: break-all;
}
.ingest-box {
  border-top: 1px dashed #e2e8f0;
  padding-top: 12px;
}
.ingest-summary {
  display: flex;
  flex-direction: column;
  gap: 3px;
  margin-bottom: 8px;
}
.ingest-summary strong {
  font-size: 13px;
  color: #0f766e;
}
.ingest-summary span {
  font-size: 11px;
  color: #64748b;
}
.file-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.file-list li {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 7px;
  background: #f8fafc;
  font-size: 11px;
}
.file-type {
  text-align: center;
  text-transform: uppercase;
  color: #1d4ed8;
  font-weight: 700;
}
.file-name {
  color: #334155;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.file-meta {
  color: #94a3b8;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-bottom: 10px;
}
.field span {
  font-size: 11px;
  color: #64748b;
}
input[type='text'],
input[type='number'] {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 9px 11px;
  font-size: 13px;
  color: #0f172a;
  outline: none;
}
input[type='text']:focus,
input[type='number']:focus {
  border-color: #2563eb;
  box-shadow: 0 0 0 3px rgb(37 99 235 / 10%);
}
.tuning-row {
  display: grid;
  grid-template-columns: 90px minmax(0, 1fr);
  gap: 12px;
  align-items: end;
}
.field.compact {
  margin-bottom: 10px;
}
input[type='range'] {
  width: 100%;
  accent-color: #1d4ed8;
}
.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
  max-height: 480px;
  overflow: auto;
}
.chunk-card,
.reference-card {
  padding: 10px 12px;
  border: 1px solid #e2e8f0;
  border-left: 3px solid #38bdf8;
  border-radius: 8px;
  background: #f8fafc;
}
.chunk-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 5px;
  font-size: 10px;
  color: #64748b;
}
.chunk-head strong {
  color: #0284c7;
}
.chunk-card p,
.reference-card p {
  margin: 0;
  font-size: 12px;
  line-height: 1.65;
  color: #334155;
  white-space: pre-wrap;
  max-height: 150px;
  overflow: auto;
}
.ask-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
}
.answer-box {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: 16px;
  align-items: start;
  margin-top: 14px;
  border-top: 1px dashed #e2e8f0;
  padding-top: 14px;
}
.answer-column {
  min-width: 0;
}
.answer-title,
.references-title {
  margin-bottom: 7px;
  font-size: 11px;
  font-weight: 700;
  color: #64748b;
  letter-spacing: 0.04em;
}
.answer-text {
  margin: 0;
  padding: 14px 16px;
  border-radius: 10px;
  background: #f0fdfa;
  border: 1px solid #99f6e4;
  color: #134e4a;
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
  max-height: 420px;
  overflow: auto;
}
.references {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  max-height: 454px;
  overflow: auto;
}
.references-title {
  position: sticky;
  top: 0;
  z-index: 1;
  padding: 4px 0;
  background: #fff;
}
.reference-card {
  border-left-color: #14b8a6;
}
.empty-state {
  padding: 16px;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  background: #f8fafc;
  color: #94a3b8;
  font-size: 12px;
  text-align: center;
}
.loading-state {
  border-color: #bfdbfe;
  background: #eff6ff;
  color: #1d4ed8;
}
.latency {
  font-size: 11px;
  color: #059669;
  background: #ecfdf5;
  padding: 3px 7px;
  border-radius: 999px;
}
.error-tip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 14px;
  border: 1px solid #fecaca;
  border-radius: 9px;
  background: #fef2f2;
  color: #b91c1c;
  font-size: 12px;
}
.error-tip button {
  border: 0;
  background: transparent;
  color: #b91c1c;
  cursor: pointer;
  font-size: 16px;
}
@media (max-width: 720px) {
  .answer-box {
    grid-template-columns: 1fr;
  }
  .answer-text,
  .references {
    max-height: none;
  }
}
@media (max-width: 980px) {
  .two-column {
    grid-template-columns: 1fr;
  }
  .kb-panel .model-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .kb-panel .file-list li {
    grid-template-columns: 40px minmax(0, 1fr) auto;
  }
  .kb-panel .file-meta {
    grid-column: auto;
  }
  .tab-bar {
    flex-direction: column;
  }
  .tab {
    width: 100%;
    box-sizing: border-box;
  }
  .hero {
    flex-direction: column;
  }
  .status-stack {
    align-items: flex-start;
  }
}
</style>
