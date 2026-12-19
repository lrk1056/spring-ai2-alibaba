<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet } from '../api/request'

interface DocView {
  id: string
  content: string
  metadata: Record<string, unknown>
  score?: number | null
}

interface DocPage {
  items: DocView[]
  total: number
  limit: number
  offset: number
}

interface MilvusStats {
  database: string
  collection: string
  embeddingDimension: number
  metricType: string
  indexType: string
  documentCount: number
  documentCountCapped: boolean
  exists?: boolean
}

interface CollectionField {
  name: string
  type: string
  primaryKey: boolean
  params: Record<string, string>
}

interface CollectionIndex {
  field: string
  indexName: string
  indexType: string
  metricType: string
  params: Record<string, string>
}

interface CollectionSchema {
  database: string
  collection: string
  exists: boolean
  loaded: boolean
  fields: CollectionField[]
  indexes: CollectionIndex[]
  message: string
}

const error = ref('')
const notice = ref('')

// ---------------------------------------------------------------- 集合信息与列表
const stats = ref<MilvusStats | null>(null)
const docs = ref<DocView[]>([])
const total = ref(0)
const pageSize = 10
const page = ref(0)
const loadingDocs = ref(false)
const seeding = ref(false)

// Collection 建表 / 删表
const schema = ref<CollectionSchema | null>(null)
const schemaLoading = ref(false)
const creatingCollection = ref(false)
const droppingCollection = ref(false)
const createForm = reactive({
  dimension: 1024,
  indexType: 'IVF_FLAT',
  metricType: 'COSINE',
  nlist: 128
})

const pageCount = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const canPrev = computed(() => page.value > 0)
const canNext = computed(() => page.value + 1 < pageCount.value)

async function loadStats() {
  try {
    const res = await api.milvus.get('/milvus/stats')
    stats.value = res.data
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function loadDocs(reset = false) {
  error.value = ''
  loadingDocs.value = true
  if (reset) page.value = 0
  try {
    const res = await api.milvus.get<DocPage>('/milvus/documents', {
      params: { limit: pageSize, offset: page.value * pageSize }
    })
    docs.value = res.data.items
    total.value = res.data.total
    if (docs.value.length === 0 && page.value > 0) {
      page.value = Math.max(0, pageCount.value - 1)
      await loadDocs()
    }
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loadingDocs.value = false
  }
}

async function refreshAll(reset = false) {
  await Promise.all([loadDocs(reset), loadStats()])
}

async function loadSchema() {
  schemaLoading.value = true
  try {
    const res = await api.milvus.get<CollectionSchema>('/milvus/collection/schema')
    schema.value = res.data
    const embedding = res.data.fields.find(field => field.type === 'FloatVector')
    if (embedding?.params.dim) createForm.dimension = Number(embedding.params.dim)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    schemaLoading.value = false
  }
}

async function createCollection() {
  error.value = ''
  notice.value = ''
  creatingCollection.value = true
  try {
    const res = await api.milvus.post<CollectionSchema>('/milvus/collection', {
      dimension: createForm.dimension,
      indexType: createForm.indexType,
      metricType: createForm.metricType,
      nlist: createForm.nlist
    })
    schema.value = res.data
    notice.value = `集合 ${res.data.collection} 创建完成，字段与索引已生效`
    await refreshAll(true)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    creatingCollection.value = false
  }
}

async function dropCollection() {
  if (!window.confirm('确定删除整个集合吗？Schema、索引和全部文档都会被删除，且不可恢复。')) return
  error.value = ''
  notice.value = ''
  droppingCollection.value = true
  try {
    await api.milvus.delete('/milvus/collection')
    notice.value = '集合已删除；需要时可重新创建，再预置数据'
    docs.value = []
    total.value = 0
    searchResults.value = []
    ragRefs.value = []
    await loadSchema()
    await refreshAll(true)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    droppingCollection.value = false
  }
}

function prevPage() {
  if (!canPrev.value) return
  page.value -= 1
  loadDocs()
}

function nextPage() {
  if (!canNext.value) return
  page.value += 1
  loadDocs()
}

// ---------------------------------------------------------------- 新增 / 修改表单
const form = reactive({ id: '', content: '', category: '', source: '', tags: '' })
const saving = ref(false)
const editing = computed(() => Boolean(form.id))

function resetForm() {
  form.id = ''
  form.content = ''
  form.category = ''
  form.source = ''
  form.tags = ''
}

function buildMetadata(): Record<string, unknown> {
  const metadata: Record<string, unknown> = {}
  if (form.category.trim()) metadata.category = form.category.trim()
  if (form.source.trim()) metadata.source = form.source.trim()
  const tags = form.tags.split(',').map(tag => tag.trim()).filter(Boolean)
  if (tags.length) metadata.tags = tags
  return metadata
}

async function submitDoc() {
  error.value = ''
  notice.value = ''
  if (!form.content.trim()) {
    error.value = '文档内容不能为空'
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await api.milvus.put(`/milvus/documents/${form.id}`, {
        content: form.content.trim(),
        metadata: buildMetadata()
      })
      notice.value = `已更新文档 ${form.id}`
    } else {
      const res = await api.milvus.post('/milvus/documents', {
        content: form.content.trim(),
        metadata: buildMetadata()
      })
      notice.value = `已写入文档 ${res.data.id}，向量与元数据已同步到 Milvus`
    }
    resetForm()
    await refreshAll(editing.value ? false : true)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    saving.value = false
  }
}

function editDoc(doc: DocView) {
  form.id = doc.id
  form.content = doc.content
  form.category = String(doc.metadata.category ?? '')
  form.source = String(doc.metadata.source ?? '')
  const tags = doc.metadata.tags
  form.tags = Array.isArray(tags) ? tags.join(', ') : String(tags ?? '')
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function removeDoc(doc: DocView) {
  if (!window.confirm(`确定删除文档 ${doc.id} 吗？`)) return
  error.value = ''
  notice.value = ''
  try {
    await api.milvus.delete(`/milvus/documents/${doc.id}`)
    notice.value = `已删除文档 ${doc.id}`
    if (form.id === doc.id) resetForm()
    await refreshAll()
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function seedDocs() {
  error.value = ''
  notice.value = ''
  seeding.value = true
  try {
    const res = await api.milvus.post('/milvus/documents/seed')
    notice.value = `预置数据完成：新增 ${res.data.added} 条，当前共 ${res.data.total} 条`
    await refreshAll(true)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    seeding.value = false
  }
}

async function clearDocs() {
  if (!window.confirm('确定清空集合中的所有文档吗？该操作不可恢复。')) return
  error.value = ''
  notice.value = ''
  try {
    const res = await api.milvus.delete('/milvus/documents')
    notice.value = `已清空 ${res.data.deletedCount} 条文档`
    resetForm()
    await refreshAll(true)
  } catch (e) {
    error.value = (e as Error).message
  }
}

// ---------------------------------------------------------------- 相似度检索
const searchQuery = ref('Milvus 的集合包含哪些字段')
const searchTopK = ref(4)
const searchThreshold = ref(0.3)
const searchResults = ref<DocView[]>([])
const searching = ref(false)

async function search() {
  error.value = ''
  notice.value = ''
  if (!searchQuery.value.trim()) {
    error.value = '请输入检索问题'
    return
  }
  searching.value = true
  try {
    const res = await api.milvus.get<DocView[]>('/milvus/search', {
      params: {
        query: searchQuery.value.trim(),
        topK: searchTopK.value,
        threshold: searchThreshold.value
      }
    })
    searchResults.value = res.data
    notice.value = `召回 ${res.data.length} 条片段（topK=${searchTopK.value}，threshold=${searchThreshold.value}）`
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    searching.value = false
  }
}

// ---------------------------------------------------------------- RAG 问答
const ragQuestion = ref('')
const ragMessages = ref<Message[]>([])
const ragRefs = ref<DocView[]>([])
const asking = ref(false)
const systemPrompt = ref('')
const showPrompt = ref(false)
let controller: AbortController | null = null

const presetQuestions = [
  'Milvus 的 Collection 至少包含哪些字段？',
  'QuestionAnswerAdvisor 在 RAG 请求里做了什么？',
  'RAG 有什么优点和局限？'
]

async function loadPrompt() {
  error.value = ''
  try {
    const res = await api.milvus.get('/milvus/rag/prompt')
    systemPrompt.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data, null, 2)
    showPrompt.value = true
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function askRag() {
  const question = ragQuestion.value.trim()
  if (!question || asking.value) return
  error.value = ''
  notice.value = ''
  ragQuestion.value = ''
  ragMessages.value.push({ role: 'user', content: question })

  const reply = reactive<Message>({ role: 'assistant', content: '' })
  ragMessages.value.push(reply)
  asking.value = true
  ragRefs.value = []

  // 先做一次检索，前端可以直观看到「模型看到的资料」；问答本身由后端 Advisor 再检索一次
  try {
    const res = await api.milvus.get<DocView[]>('/milvus/search', {
      params: { query: question, topK: 4, threshold: 0.35 }
    })
    ragRefs.value = res.data
  } catch (e) {
    error.value = `检索失败：${(e as Error).message}`
  }

  controller = new AbortController()
  try {
    await streamGet(
      streamUrls.milvusRagChat,
      { question },
      chunk => { reply.content += chunk },
      controller.signal
    )
    if (!reply.content) {
      reply.content = '（没有返回内容：请确认 AI_DASHSCOPE_API_KEY、Milvus 连接，以及知识库中已有文档）'
    }
  } catch (e) {
    if ((e as Error).name !== 'AbortError') {
      error.value = (e as Error).message
      if (!reply.content) reply.content = '（本次调用失败，请检查后端日志）'
    }
  } finally {
    asking.value = false
    controller = null
  }
}

function stopRag() {
  controller?.abort()
  controller = null
  asking.value = false
}

function clearRag() {
  controller?.abort()
  controller = null
  asking.value = false
  ragMessages.value = []
  ragRefs.value = []
}

// ---------------------------------------------------------------- 展示辅助
function excerpt(text: string, size = 180): string {
  return text.length > size ? `${text.slice(0, size)}…` : text
}

function metaTags(doc: DocView): string[] {
  const tags: string[] = []
  const category = doc.metadata.category
  const source = doc.metadata.source
  if (category) tags.push(String(category))
  if (source) tags.push(String(source))
  const rawTags = doc.metadata.tags
  if (Array.isArray(rawTags)) tags.push(...rawTags.map(String))
  else if (rawTags) tags.push(String(rawTags))
  return tags
}

function scoreText(score?: number | null): string {
  return typeof score === 'number' ? score.toFixed(4) : '—'
}

onMounted(async () => {
  await loadSchema()
  await refreshAll(true)
  await loadPrompt()
})
</script>

<template>
  <div class="view">
    <p class="tip">
      课程11 演示 Milvus 向量库：左侧对 Collection 中的文档做增删改查，中间查看相似度召回，
      下方用 <code>ChatClient + 系统提示词 + QuestionAnswerAdvisor</code> 完成基础 RAG 问答。
      写入与检索都会调用 DashScope Embedding（text-embedding-v3，1024 维），请先启动本地 Milvus（8093 后端）。
    </p>

    <section class="stats-bar">
      <div class="stat">
        <span class="stat-label">Collection</span>
        <strong>{{ stats?.collection ?? '—' }}</strong>
      </div>
      <div class="stat">
        <span class="stat-label">文档数</span>
        <strong>{{ stats?.documentCount ?? total }}{{ stats?.documentCountCapped ? '+' : '' }}</strong>
      </div>
      <div class="stat">
        <span class="stat-label">向量维度</span>
        <strong>{{ stats?.embeddingDimension ?? '—' }}</strong>
      </div>
      <div class="stat">
        <span class="stat-label">索引 / 度量</span>
        <strong>{{ stats?.indexType ?? '—' }} · {{ stats?.metricType ?? '—' }}</strong>
      </div>
      <div class="stats-actions">
        <button class="btn small" :disabled="loadingDocs" @click="refreshAll()">刷新</button>
        <button class="btn small" :disabled="seeding" @click="seedDocs">
          {{ seeding ? '写入中…' : '预置演示数据' }}
        </button>
        <button class="btn small danger" @click="clearDocs">清空集合</button>
      </div>
    </section>

    <p v-if="notice" class="notice">{{ notice }}</p>

    <section class="card collection-card">
      <div class="card-head">
        <div>
          <h4>Collection 管理（Schema / 建表 / 删表）</h4>
          <p class="hint">建表使用固定 Schema：doc_id、content、metadata、embedding，并同时创建索引、load 集合。</p>
        </div>
        <div class="inline-row collection-actions">
          <button class="btn small" :disabled="schemaLoading" @click="loadSchema">
            {{ schemaLoading ? '读取中…' : '刷新 Schema' }}
          </button>
          <button class="btn small danger" :disabled="droppingCollection || !schema?.exists" @click="dropCollection">
            {{ droppingCollection ? '删除中…' : '删除集合' }}
          </button>
        </div>
      </div>

      <div class="collection-grid">
        <div class="schema-pane">
          <div class="schema-status">
            <span class="dot" :class="{ on: schema?.exists }"></span>
            <strong>{{ schema?.collection ?? stats?.collection ?? '—' }}</strong>
            <span v-if="schema?.exists" class="chip">已创建</span>
            <span v-else class="chip warn">不存在</span>
            <span v-if="schema?.exists" class="chip">{{ schema?.loaded ? '已加载' : '未加载' }}</span>
            <span class="chip">{{ schema?.database ?? 'default' }}</span>
          </div>

          <table v-if="schema?.exists && schema.fields.length" class="schema-table">
            <thead>
              <tr><th>字段</th><th>类型</th><th>主键</th><th>参数</th></tr>
            </thead>
            <tbody>
              <tr v-for="field in schema.fields" :key="field.name">
                <td><code>{{ field.name }}</code></td>
                <td>{{ field.type }}</td>
                <td>{{ field.primaryKey ? '是' : '—' }}</td>
                <td class="params">
                  {{ Object.entries(field.params).map(([k, v]) => `${k}=${v}`).join(', ') || '—' }}
                </td>
              </tr>
            </tbody>
          </table>

          <div v-if="schema?.exists" class="index-list">
            <span class="refs-title">索引</span>
            <span v-for="idx in schema.indexes" :key="idx.indexName" class="index-item">
              <code>{{ idx.field }}</code> · {{ idx.indexType }} · {{ idx.metricType }}
              <span class="params">
                {{ Object.entries(idx.params)
                  .filter(([k]) => k !== 'index_type' && k !== 'metric_type')
                  .map(([k, v]) => `${k}=${v}`).join(', ') }}
              </span>
            </span>
          </div>
          <p v-else class="empty">{{ schema?.message || '集合不存在，可先在右侧创建。' }}</p>
        </div>

        <div class="create-pane">
          <h5>创建集合</h5>
          <p class="hint">维度必须与 Embedding 模型一致（text-embedding-v3 = 1024）。</p>
          <div class="form-row">
            <label>维度<input v-model.number="createForm.dimension" type="number" min="1" max="32768" /></label>
            <label>nlist<input v-model.number="createForm.nlist" type="number" min="1" max="65536" /></label>
          </div>
          <div class="form-row">
            <label>索引
              <select v-model="createForm.indexType">
                <option value="IVF_FLAT">IVF_FLAT</option>
                <option value="HNSW">HNSW</option>
                <option value="FLAT">FLAT</option>
                <option value="AUTOINDEX">AUTOINDEX</option>
              </select>
            </label>
            <label>度量
              <select v-model="createForm.metricType">
                <option value="COSINE">COSINE</option>
                <option value="L2">L2</option>
                <option value="IP">IP</option>
              </select>
            </label>
          </div>
          <button class="btn primary" :disabled="creatingCollection || schema?.exists" @click="createCollection">
            {{ creatingCollection ? '创建中…' : schema?.exists ? '集合已存在' : '创建集合' }}
          </button>
          <p class="hint">删除集合后文档接口会暂时不可用；重新创建并预置数据即可恢复。</p>
        </div>
      </div>
    </section>

    <div class="milvus-layout">
      <section class="card">
        <div class="card-head">
          <div>
            <h4>{{ editing ? `修改文档：${form.id}` : '新增文档' }}</h4>
            <p class="hint">content 会生成 embedding；metadata 以 JSON 存入 Milvus，可在检索结果中看到。</p>
          </div>
          <button v-if="editing" class="link-btn" @click="resetForm">取消修改</button>
        </div>

        <div class="form-grid">
          <label>
            <span>内容</span>
            <textarea v-model="form.content" rows="6" placeholder="输入要写入知识库的文档内容…" />
          </label>
          <div class="form-row">
            <label>
              <span>分类 category</span>
              <input v-model="form.category" placeholder="例如：向量库" />
            </label>
            <label>
              <span>来源 source</span>
              <input v-model="form.source" placeholder="例如：课程讲义" />
            </label>
          </div>
          <label>
            <span>标签 tags（逗号分隔）</span>
            <input v-model="form.tags" placeholder="milvus, rag" />
          </label>
          <button class="btn primary" :disabled="saving" @click="submitDoc">
            {{ saving ? '写入中…' : editing ? '保存修改（upsert）' : '写入 Milvus' }}
          </button>
          <p class="hint form-note">
            修改使用 Milvus 原生 <code>upsert</code>：Spring AI 2.1.0 的 MilvusVectorStore 未实现
            <code>VectorStore#upsert</code>，如果先 delete 再 add，会多一次向量化且存在短暂空窗。
          </p>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <div>
            <h4>Collection 文档（{{ total }} 条）</h4>
            <p class="hint">按 createdAt 倒序，每页 {{ pageSize }} 条。</p>
          </div>
          <div class="pager">
            <button class="btn small" :disabled="!canPrev || loadingDocs" @click="prevPage">上一页</button>
            <span>{{ page + 1 }} / {{ pageCount }}</span>
            <button class="btn small" :disabled="!canNext || loadingDocs" @click="nextPage">下一页</button>
          </div>
        </div>

        <div v-if="loadingDocs" class="empty">加载中…</div>
        <ul v-else-if="docs.length" class="doc-list">
          <li v-for="doc in docs" :key="doc.id" class="doc-item">
            <div class="doc-main">
              <div class="doc-meta">
                <code class="doc-id">{{ doc.id }}</code>
                <span v-for="tag in metaTags(doc)" :key="tag" class="chip">{{ tag }}</span>
              </div>
              <p class="doc-text">{{ excerpt(doc.content) }}</p>
            </div>
            <div class="doc-actions">
              <button class="link-btn" @click="editDoc(doc)">编辑</button>
              <button class="link-btn danger" @click="removeDoc(doc)">删除</button>
            </div>
          </li>
        </ul>
        <p v-else class="empty">集合为空。点击上方「预置演示数据」，或先写入一条文档。</p>
      </section>
    </div>

    <section class="card search-card">
      <div class="card-head">
        <div>
          <h4>相似度检索（VectorStore.similaritySearch）</h4>
          <p class="hint">这一步只做向量召回，不调用大模型；分数为 COSINE 相似度。</p>
        </div>
      </div>
      <div class="search-row">
        <input v-model="searchQuery" placeholder="输入检索问题" @keydown.enter="search" />
        <label class="inline-field">
          topK
          <input v-model.number="searchTopK" type="number" min="1" max="20" />
        </label>
        <label class="inline-field">
          threshold
          <input v-model.number="searchThreshold" type="number" min="0" max="1" step="0.05" />
        </label>
        <button class="btn primary" :disabled="searching" @click="search">
          {{ searching ? '检索中…' : '检索' }}
        </button>
      </div>

      <ul v-if="searchResults.length" class="search-results">
        <li v-for="(item, index) in searchResults" :key="item.id" class="search-item">
          <div class="search-head">
            <span class="rank">#{{ index + 1 }}</span>
            <code class="doc-id">{{ item.id }}</code>
            <span v-for="tag in metaTags(item)" :key="tag" class="chip">{{ tag }}</span>
            <span class="score">score {{ scoreText(item.score) }}</span>
          </div>
          <p class="doc-text">{{ item.content }}</p>
        </li>
      </ul>
      <p v-else class="empty">还没有召回结果。先写入文档，再输入与文档相关的问题。</p>
    </section>

    <section class="card rag-card">
      <div class="card-head">
        <div>
          <h4>RAG 问答（ChatClient + 系统提示词 + QuestionAnswerAdvisor）</h4>
          <p class="hint">Advisor 会按问题检索 topK=4、相似度阈值 0.35；系统提示词要求「只依据参考资料回答」。</p>
        </div>
        <div class="inline-row rag-actions">
          <button class="link-btn" @click="showPrompt ? (showPrompt = false) : loadPrompt()">
            {{ showPrompt ? '收起系统提示词' : '查看系统提示词' }}
          </button>
          <button class="link-btn" @click="clearRag">清空对话</button>
        </div>
      </div>

      <pre v-if="showPrompt && systemPrompt" class="prompt-text">{{ systemPrompt }}</pre>

      <div v-if="ragRefs.length || asking" class="refs">
        <div class="refs-title">
          命中资料
          <span>{{ ragRefs.length }} 条</span>
        </div>
        <ol class="refs-list">
          <li v-for="ref in ragRefs" :key="ref.id">
            <code>{{ ref.id }}</code>
            <span class="ref-score">{{ scoreText(ref.score) }}</span>
            <p>{{ excerpt(ref.content, 140) }}</p>
          </li>
        </ol>
      </div>

      <MessageList :messages="ragMessages" :streaming="asking">
        <template #empty>
          <div class="empty">
            试着问：「Milvus 的 Collection 包含哪些字段？」<br />
            回答只依据下方命中的资料，资料不足时应当明确说明。
          </div>
        </template>
      </MessageList>

      <ChatPanel
        v-model="ragQuestion"
        :loading="asking"
        :preset-questions="presetQuestions"
        placeholder="例如：QuestionAnswerAdvisor 在 RAG 里做了什么？"
        @send="askRag"
        @stop="stopRag"
      />
    </section>

    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>

<style scoped>
.stats-bar {
  display: flex;
  align-items: center;
  gap: 22px;
  flex-wrap: wrap;
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 12px 16px;
  margin-bottom: 12px;
}
.stat { display: flex; flex-direction: column; gap: 2px; }
.stat-label { font-size: 11px; color: #9ca3af; }
.stat strong { font-size: 13px; color: #111827; }
.stats-actions { margin-left: auto; display: flex; gap: 8px; flex-wrap: wrap; }

.notice {
  margin: 0 0 12px;
  padding: 8px 12px;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  color: #047857;
  border-radius: 6px;
  font-size: 12px;
}

.collection-card { margin-bottom: 16px; }
.collection-actions { margin: 0; }
.collection-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(280px, 360px);
  gap: 18px;
  align-items: start;
}
@media (max-width: 1080px) {
  .collection-grid { grid-template-columns: 1fr; }
}
.schema-pane { min-width: 0; }
.schema-status { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 10px; }
.schema-status strong { font-size: 13px; }
.dot { width: 8px; height: 8px; border-radius: 50%; background: #d1d5db; display: inline-block; }
.dot.on { background: #10b981; box-shadow: 0 0 0 3px #d1fae5; }
.chip.warn { color: #b45309; background: #fffbeb; }
.schema-table { width: 100%; border-collapse: collapse; font-size: 12px; }
.schema-table th, .schema-table td {
  text-align: left;
  padding: 6px 8px;
  border-bottom: 1px solid #eef0f3;
  vertical-align: top;
}
.schema-table th { color: #6b7280; font-weight: 500; background: #fafbfc; }
.params { color: #6b7280; word-break: break-all; }
.index-list { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; margin-top: 10px; font-size: 12px; }
.index-item { color: #374151; background: #f8fafc; border-radius: 6px; padding: 4px 8px; }
.create-pane { border-left: 1px dashed #e5e7eb; padding-left: 18px; }
@media (max-width: 1080px) {
  .create-pane { border-left: 0; border-top: 1px dashed #e5e7eb; padding-left: 0; padding-top: 14px; }
}
.create-pane h5 { margin: 0 0 4px; font-size: 13px; }
.create-pane label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: #4b5563; margin-bottom: 8px; }
.create-pane input, .create-pane select {
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 7px 8px;
  font-size: 13px;
  font-family: inherit;
  background: #fff;
}

.milvus-layout {
  display: grid;
  grid-template-columns: minmax(320px, 420px) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
  margin-bottom: 16px;
}
@media (max-width: 1080px) {
  .milvus-layout { grid-template-columns: 1fr; }
}

.card {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 16px;
}
.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.card-head h4 { margin: 0 0 4px; font-size: 14px; }
.hint { margin: 0; font-size: 12px; color: #6b7280; line-height: 1.5; }

.form-grid { display: flex; flex-direction: column; gap: 10px; }
.form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.form-grid label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: #4b5563; }
.form-grid textarea,
.form-grid input,
.search-row input {
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 8px;
  font-size: 13px;
  font-family: inherit;
  width: 100%;
}
.form-grid textarea { resize: vertical; }
.form-note { padding-top: 2px; }

.pager { display: flex; align-items: center; gap: 8px; font-size: 12px; color: #6b7280; }

.doc-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; max-height: 430px; overflow-y: auto; }
.doc-item {
  display: flex;
  gap: 10px;
  justify-content: space-between;
  border: 1px solid #eef0f3;
  border-radius: 6px;
  padding: 10px;
}
.doc-main { min-width: 0; }
.doc-meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-bottom: 4px; }
.doc-id { font-size: 11px; color: #6b7280; background: #f3f4f6; padding: 1px 5px; border-radius: 4px; }
.chip { font-size: 11px; color: #1d4ed8; background: #eff6ff; border-radius: 10px; padding: 1px 8px; }
.doc-text { margin: 0; font-size: 12px; line-height: 1.6; color: #374151; word-break: break-word; }
.doc-actions { display: flex; flex-direction: column; gap: 6px; flex-shrink: 0; }
.link-btn { border: 0; background: transparent; padding: 0; color: #2563eb; font-size: 12px; cursor: pointer; }
.link-btn:disabled { opacity: .5; cursor: not-allowed; }
.link-btn.danger { color: #dc2626; }

.search-card, .rag-card { margin-bottom: 16px; }
.search-row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; margin-bottom: 12px; }
.search-row input { flex: 1; min-width: 200px; }
.inline-field { display: flex; align-items: center; gap: 6px; font-size: 12px; color: #6b7280; white-space: nowrap; }
.inline-field input { width: 84px; }

.search-results { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.search-item { border: 1px solid #eef0f3; border-radius: 6px; padding: 10px; }
.search-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 6px; }
.rank { font-size: 11px; color: #fff; background: #2563eb; border-radius: 10px; padding: 1px 7px; }
.score { margin-left: auto; font-size: 12px; color: #059669; font-weight: 600; }

.prompt-text {
  background: #0f172a;
  color: #e5e7eb;
  border-radius: 6px;
  padding: 12px;
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  margin: 0 0 12px;
}
.refs { border: 1px dashed #d1d5db; border-radius: 6px; padding: 10px 12px; margin-bottom: 12px; }
.refs-title { font-size: 12px; color: #4b5563; margin-bottom: 6px; }
.refs-title span { color: #2563eb; margin-left: 6px; }
.refs-list { margin: 0; padding-left: 18px; font-size: 12px; color: #374151; }
.refs-list li { margin-bottom: 6px; }
.refs-list p { margin: 2px 0 0; color: #6b7280; line-height: 1.5; }
.ref-score { margin-left: 6px; color: #059669; }
.rag-actions { margin: 0; }
</style>
