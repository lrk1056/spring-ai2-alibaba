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

interface EsIndexInfo {
  indexName: string
  documentCount: number
  retrieverType: string
}

/** 检索模式：与后端四条链路一一对应 */
type RetrieveMode = 'knn' | 'hybrid' | 'hyde' | 'rerank'

/** 问答链路：kNN 基线 / HyDE 链路 / component 完整链 */
type ChatMode = 'knn' | 'hyde' | 'component'

/** 页面顶层标签页 */
type PageTab = 'retrieve' | 'corpus' | 'chat'

/**
 * 流程链的单个环节；llm=true 的环节会发生真实的模型调用（调试耗时重点排查处）。
 */
interface FlowStep {
  label: string
  llm?: boolean
}

const error = ref('')

// ---------------------------------------------------------------- 页面标签
const activeTab = ref<PageTab>('retrieve')

const pageTabs: { tab: PageTab; label: string; endpoint: string }[] = [
  { tab: 'retrieve', label: '检索对照', endpoint: 'GET /es/*' },
  { tab: 'corpus', label: '语料管理', endpoint: 'POST /es/documents' },
  { tab: 'chat', label: 'RAG 问答', endpoint: 'GET /es/*/chat/stream' }
]

// ---------------------------------------------------------------- 索引信息
const indexInfo = ref<EsIndexInfo | null>(null)
const loadingIndex = ref(false)

/** 拉取索引状态（索引名 / 文档数 / 检索模式）：接口能返回即说明 ES 可达且向量库装配成功。 */
async function loadIndex() {
  loadingIndex.value = true
  try {
    const res = await api.esRag.get<EsIndexInfo>('/es/index')
    indexInfo.value = res.data
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loadingIndex.value = false
  }
}

// ---------------------------------------------------------------- 检索模式对照
const retrieveQuery = ref('RRF 是怎么把 BM25 和 kNN 两路结果合并的？')
const retrieveTopK = ref(4)
const retrieveMode = ref<RetrieveMode>('knn')
const retrieving = ref(false)
const retrieveResults = ref<DocView[]>([])
const hydeDoc = ref('')

const modeButtons: {
  mode: RetrieveMode
  label: string
  hint: string
  endpoint: string
  flow: FlowStep[]
}[] = [
  {
    mode: 'knn',
    label: 'kNN 基线',
    hint: '只走向量相似度，同义改写友好，精确词容易漏',
    endpoint: 'GET /es/documents/search',
    flow: [
      { label: '用户问题' },
      { label: 'text-embedding-v3 向量化' },
      { label: 'ES kNN（dense_vector）' },
      { label: 'TopK + 相似度阈值' }
    ]
  },
  {
    mode: 'hybrid',
    label: 'BM25 + kNN',
    hint: '两路召回 + RRF 融合，兼顾关键词与语义',
    endpoint: 'GET /es/retriever/hybrid',
    flow: [
      { label: '用户问题' },
      { label: 'BM25 召回（倒排索引）' },
      { label: 'kNN 召回（向量）' },
      { label: 'RRF 融合（rank_constant=60）' },
      { label: 'TopK' }
    ]
  },
  {
    mode: 'hyde',
    label: 'HyDE 检索',
    hint: '先让模型补一段假设答案，再拿它做向量检索',
    endpoint: 'GET /es/retriever/hyde',
    flow: [
      { label: '用户问题' },
      { label: 'LLM 生成假设性文档', llm: true },
      { label: '假设文档向量化' },
      { label: 'kNN 检索' },
      { label: 'TopK' }
    ]
  },
  {
    mode: 'rerank',
    label: 'kNN + Rerank',
    hint: 'kNN 粗排候选集，gte-rerank 交叉打分重排',
    endpoint: 'GET /es/rerank',
    flow: [
      { label: '用户问题' },
      { label: 'kNN 粗排候选集' },
      { label: 'gte-rerank 交叉打分', llm: true },
      { label: '按相关性重排' }
    ]
  }
]

const modeHint = computed(
  () => modeButtons.find(m => m.mode === retrieveMode.value)?.hint ?? ''
)

/** 当前检索模式对应的后端 endpoint（展示在按钮上，方便对照 api.http 调试）。 */
const retrieveEndpoint = computed(
  () => modeButtons.find(m => m.mode === retrieveMode.value)?.endpoint ?? ''
)

/** 当前检索模式的后端实现流程链。 */
const retrieveFlow = computed<FlowStep[]>(
  () => modeButtons.find(m => m.mode === retrieveMode.value)?.flow ?? []
)

/** 语料写入的后端流程链（不随模式切换）。 */
const corpusFlow: FlowStep[] = [
  { label: '文档内容' },
  { label: 'text-embedding-v3 向量化（1024 维）' },
  { label: '写入 ES 索引' },
  { label: '≈1s refresh 后可检索' }
]

/**
 * 检索模式对照：按当前模式调对应接口，直接展示召回结果（不经过大模型）。
 *
 * HyDE 模式先调 /es/transform/hyde 拿到「假设性文档」展示，
 * 再调 /es/retriever/hyde 看用它检索到的真实文档，直观呈现两步过程。
 */
async function runRetrieve() {
  const query = retrieveQuery.value.trim()
  if (!query) return
  retrieving.value = true
  error.value = ''
  retrieveResults.value = []
  hydeDoc.value = ''
  try {
    if (retrieveMode.value === 'hyde') {
      // 先展示假设文档，再看用它检索到的真实文档
      const transform = await api.esRag.get<{ original: string; hypotheticalDocument: string }>(
        '/es/transform/hyde', { params: { query } }
      )
      hydeDoc.value = transform.data.hypotheticalDocument
    }
    const paths: Record<RetrieveMode, string> = {
      knn: '/es/documents/search',
      hybrid: '/es/retriever/hybrid',
      hyde: '/es/retriever/hyde',
      rerank: '/es/rerank'
    }
    const res = await api.esRag.get<DocView[]>(paths[retrieveMode.value], {
      params: { query, topK: retrieveTopK.value }
    })
    retrieveResults.value = res.data
  } catch (e) {
    error.value = `检索失败：${(e as Error).message}`
  } finally {
    retrieving.value = false
  }
}

/** 相似度得分格式化：null 显示「-」（混合检索当前版本不返回 score）。 */
function scoreText(score?: number | null) {
  return score == null ? '-' : score.toFixed(4)
}

/** 长文本截断展示。 */
function excerpt(text: string, max: number) {
  return text.length > max ? `${text.slice(0, max)}…` : text
}

// ---------------------------------------------------------------- 语料管理
const docForm = reactive({ content: '', category: '课程补充' })
const addingDoc = ref(false)

/**
 * 写入语料：POST /es/documents，后端自动生成 ID 并向量化入 ES。
 * 成功后刷新索引状态，让顶部文档数同步变化。
 */
async function addDoc() {
  const content = docForm.content.trim()
  if (!content) return
  addingDoc.value = true
  error.value = ''
  try {
    await api.esRag.post('/es/documents', {
      content,
      metadata: { category: docForm.category, source: 'frontend' }
    })
    docForm.content = ''
    await loadIndex()
  } catch (e) {
    error.value = `写入失败：${(e as Error).message}`
  } finally {
    addingDoc.value = false
  }
}

// ---------------------------------------------------------------- RAG 问答
const chatMode = ref<ChatMode>('knn')
const ragQuestion = ref('')
const asking = ref(false)
const ragMessages = ref<Message[]>([])
const ragRefs = ref<DocView[]>([])
let controller: AbortController | null = null

const chatModes: {
  mode: ChatMode
  label: string
  endpoint: string
  flow: FlowStep[]
}[] = [
  {
    mode: 'knn',
    label: 'kNN 基线',
    endpoint: 'GET /es/rag/chat/stream',
    flow: [
      { label: '问题' },
      { label: 'QuestionAnswerAdvisor：kNN 检索 topK=4' },
      { label: '拼接【参考资料】' },
      { label: 'qwen-plus 生成', llm: true },
      { label: 'SSE 流式返回' }
    ]
  },
  {
    mode: 'hyde',
    label: 'HyDE 链路',
    endpoint: 'GET /es/hyde/chat/stream',
    flow: [
      { label: '问题' },
      { label: 'HyDE：LLM 生成假设答案', llm: true },
      { label: '假设答案 kNN 检索' },
      { label: '手工拼【参考资料】' },
      { label: 'qwen-plus 生成', llm: true },
      { label: 'SSE 流式返回' }
    ]
  },
  {
    mode: 'component',
    label: 'component 完整链',
    endpoint: 'GET /es/component/chat/stream',
    flow: [
      { label: '问题' },
      { label: '改写：补全指代/压缩/翻译', llm: true },
      { label: 'HyDE 假设文档', llm: true },
      { label: '多查询扩展 ×3', llm: true },
      { label: 'BM25+kNN+RRF 混合检索' },
      { label: 'gte-rerank 精排', llm: true },
      { label: 'qwen-plus 生成', llm: true },
      { label: 'SSE 流式返回' }
    ]
  }
]

/** 当前问答链路对应的后端实现流程链。 */
const chatFlow = computed<FlowStep[]>(
  () => chatModes.find(m => m.mode === chatMode.value)?.flow ?? []
)

/** 当前问答链路的展示名（RAG 问答卡片标题用）。 */
const chatModeLabel = computed(
  () => chatModes.find(m => m.mode === chatMode.value)?.label ?? ''
)

/** 当前问答链路对应的流式 endpoint（发送按钮徽标用）。 */
const chatEndpoint = computed(
  () => chatModes.find(m => m.mode === chatMode.value)?.endpoint ?? ''
)

const presetQuestions = [
  'RRF 是怎么把 BM25 和 kNN 两路结果合并的？',
  '那个先用大模型补全假设答案再搜文档的方法叫什么？',
  '精排（Rerank）在 RAG 里解决什么问题？'
]

const chatUrl = computed(() =>
  chatMode.value === 'knn'
    ? streamUrls.esRagChat
    : chatMode.value === 'hyde'
      ? streamUrls.esRagHydeChat
      : streamUrls.esRagComponentChat
)

/**
 * RAG 问答：SSE 流式接收答案，逐段追加到助手消息实现打字机效果。
 *
 * kNN / HyDE 链路先单独检索一次展示「命中资料」（模型看到的片段），
 * component 完整链路由后端 Advisor 内部检索，前端不预取。
 */
async function askRag() {
  const question = ragQuestion.value.trim()
  if (!question || asking.value) return
  ragMessages.value.push({ role: 'user', content: question })

  const reply = reactive<Message>({ role: 'assistant', content: '' })
  ragMessages.value.push(reply)
  asking.value = true
  ragRefs.value = []

  // kNN / HyDE 链路：先单独检索一次，直观展示「模型看到的资料」；component 链路由 Advisor 内部检索
  if (chatMode.value !== 'component') {
    try {
      const path = chatMode.value === 'knn' ? '/es/documents/search' : '/es/retriever/hyde'
      const res = await api.esRag.get<DocView[]>(path, { params: { query: question, topK: 4 } })
      ragRefs.value = res.data
    } catch (e) {
      error.value = `检索失败：${(e as Error).message}`
    }
  }

  controller = new AbortController()
  try {
    await streamGet(
      chatUrl.value,
      { question },
      chunk => { reply.content += chunk },
      controller.signal
    )
    if (!reply.content) {
      reply.content = '（没有返回内容：请确认 AI_DASHSCOPE_API_KEY、Elasticsearch(localhost:9200) 已启动且索引中有语料）'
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

/** 中止当前流式请求（fetch 的 AbortController）。 */
function stopRag() {
  controller?.abort()
  controller = null
  asking.value = false
}

onMounted(loadIndex)
</script>

<template>
  <div>
    <!-- 连接状态栏：常驻顶部，任何标签页下都能看到索引健康状态 -->
    <section class="stats-bar">
      <div class="stat">
        <span class="stat-label">索引</span>
        <strong>{{ indexInfo?.indexName || '-' }}</strong>
      </div>
      <div class="stat">
        <span class="stat-label">文档数</span>
        <strong>{{ indexInfo?.documentCount ?? '-' }}</strong>
      </div>
      <div class="stat">
        <span class="stat-label">检索模式</span>
        <strong>{{ indexInfo?.retrieverType || '-' }}</strong>
      </div>
      <div class="stats-actions">
        <button class="btn" :disabled="loadingIndex" @click="loadIndex">
          刷新 <span class="endpoint">GET /es/index</span>
        </button>
      </div>
    </section>

    <!-- 顶层标签页：检索对照 / 语料管理 / RAG 问答 -->
    <nav class="page-tabs">
      <button
        v-for="t in pageTabs"
        :key="t.tab"
        class="page-tab"
        :class="{ active: activeTab === t.tab }"
        @click="activeTab = t.tab"
      >
        <span class="page-tab-label">{{ t.label }}</span>
        <span class="endpoint">{{ t.endpoint }}</span>
      </button>
    </nav>

    <!-- ================================================== 标签1：检索模式对照 -->
    <section v-show="activeTab === 'retrieve'" class="card">
      <div class="card-head">
        <div>
          <h4>检索模式对照（不经过大模型，直接看召回）</h4>
          <p class="hint">{{ modeHint }}</p>
        </div>
      </div>

      <!-- 模式选择：每个模式标签上直接标注它调用的 endpoint -->
      <div class="mode-tabs">
        <button
          v-for="m in modeButtons"
          :key="m.mode"
          class="mode-tab"
          :class="{ active: retrieveMode === m.mode }"
          @click="retrieveMode = m.mode"
        >
          {{ m.label }}
          <span class="endpoint">{{ m.endpoint }}</span>
        </button>
      </div>

      <!-- 后端实现流程链：标出哪些环节会真实调用 LLM -->
      <div class="flow-strip">
        <span class="flow-label">后端流程</span>
        <template v-for="(step, i) in retrieveFlow" :key="i">
          <span v-if="i > 0" class="flow-arrow">→</span>
          <span class="flow-step" :class="{ llm: step.llm }">
            {{ step.label }}<em v-if="step.llm">LLM</em>
          </span>
        </template>
      </div>

      <div class="retrieve-row">
        <input
          v-model="retrieveQuery"
          placeholder="输入检索语句，例如：RRF 是怎么合并两路结果的？"
          @keydown.enter="runRetrieve"
        />
        <select v-model.number="retrieveTopK">
          <option :value="3">top 3</option>
          <option :value="4">top 4</option>
          <option :value="6">top 6</option>
        </select>
        <button class="btn primary" :disabled="retrieving" @click="runRetrieve">
          {{ retrieving ? '检索中…' : '检索' }}
          <span class="endpoint on-primary">{{ retrieveEndpoint }}</span>
        </button>
      </div>

      <!-- HyDE 模式额外展示：模型为问题生成的「假设性文档」 -->
      <p v-if="hydeDoc" class="hyde-doc">
        <strong>HyDE 假设性文档</strong>
        <span class="endpoint">GET /es/transform/hyde</span>
        <br />{{ hydeDoc }}
      </p>

      <ol class="refs-list">
        <li v-for="doc in retrieveResults" :key="doc.id">
          <code>{{ doc.id.slice(0, 8) }}</code>
          <span class="ref-score">{{ scoreText(doc.score) }}</span>
          <span class="ref-category">{{ doc.metadata?.category || '-' }}</span>
          <p>{{ excerpt(doc.content, 200) }}</p>
        </li>
        <li v-if="!retrieving && retrieveResults.length === 0" class="empty-line">
          还没有结果：点上方「检索」对比四种模式的召回差异。
        </li>
      </ol>
    </section>

    <!-- ================================================== 标签2：语料管理 -->
    <section v-show="activeTab === 'corpus'" class="card">
      <div class="card-head">
        <div>
          <h4>语料管理</h4>
          <p class="hint">新文档经 text-embedding-v3 向量化后写入 ES 索引（写入后约 1 秒可被检索到）。写入后可切到「检索对照」验证召回。</p>
        </div>
      </div>

      <!-- 后端实现流程链 -->
      <div class="flow-strip">
        <span class="flow-label">后端流程</span>
        <template v-for="(step, i) in corpusFlow" :key="i">
          <span v-if="i > 0" class="flow-arrow">→</span>
          <span class="flow-step" :class="{ llm: step.llm }">
            {{ step.label }}<em v-if="step.llm">LLM</em>
          </span>
        </template>
      </div>

      <div class="form-grid">
        <label>
          文档内容
          <textarea v-model="docForm.content" rows="3" placeholder="粘贴一段课程资料…" />
        </label>
        <label>
          分类（metadata.category）
          <input v-model="docForm.category" placeholder="如 hybrid / elasticsearch / spring-ai" />
        </label>
        <div class="doc-actions">
          <button class="btn primary" :disabled="addingDoc || !docForm.content.trim()" @click="addDoc">
            {{ addingDoc ? '写入中…' : '写入 ES' }}
            <span class="endpoint on-primary">POST /es/documents</span>
          </button>
        </div>
      </div>
    </section>

    <!-- ================================================== 标签3：RAG 问答 -->
    <section v-show="activeTab === 'chat'" class="card rag-card">
      <div class="card-head">
        <div>
          <h4>RAG 问答 · {{ chatModeLabel }}</h4>
          <p class="hint">同一份索引，三条链路只差检索方式：kNN 基线最快；component 完整链召回最稳但每次问答有多次额外模型调用。</p>
        </div>
      </div>

      <!-- 链路选择：每个链路标签标注它的流式 endpoint -->
      <div class="mode-tabs">
        <button
          v-for="m in chatModes"
          :key="m.mode"
          class="mode-tab"
          :class="{ active: chatMode === m.mode }"
          @click="chatMode = m.mode"
        >
          {{ m.label }}
          <span class="endpoint">{{ m.endpoint }}</span>
        </button>
      </div>

      <!-- 后端实现流程链：LLM 环节数量 = 该链路的调用成本 -->
      <div class="flow-strip">
        <span class="flow-label">后端流程</span>
        <template v-for="(step, i) in chatFlow" :key="i">
          <span v-if="i > 0" class="flow-arrow">→</span>
          <span class="flow-step" :class="{ llm: step.llm }">
            {{ step.label }}<em v-if="step.llm">LLM</em>
          </span>
        </template>
      </div>

      <div v-if="ragRefs.length" class="refs-block">
        <div class="refs-title">命中资料 <span>{{ ragRefs.length }} 条</span></div>
        <ol class="refs-list">
          <li v-for="ref in ragRefs" :key="ref.id">
            <code>{{ ref.id.slice(0, 8) }}</code>
            <span class="ref-score">{{ scoreText(ref.score) }}</span>
            <span class="ref-category">{{ ref.metadata?.category || '-' }}</span>
            <p>{{ excerpt(ref.content, 140) }}</p>
          </li>
        </ol>
      </div>

      <MessageList :messages="ragMessages" :streaming="asking">
        <template #empty>
          <div class="empty">
            试着问：「RRF 是怎么把 BM25 和 kNN 两路结果合并的？」<br />
            切到 HyDE 链路再问「那个先用大模型补全假设答案再搜文档的方法叫什么？」——这种口语化指代正是 HyDE 的主场。
          </div>
        </template>
      </MessageList>

      <ChatPanel
        v-model="ragQuestion"
        :loading="asking"
        :preset-questions="presetQuestions"
        :endpoint-label="chatEndpoint"
        placeholder="例如：混合检索相比纯向量检索好在哪？"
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
.stats-actions { margin-left: auto; display: flex; gap: 8px; }

/* 顶层标签页 */
.page-tabs {
  display: flex;
  gap: 6px;
  margin-bottom: 12px;
  border-bottom: 2px solid #e5e7eb;
}
.page-tab {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  border: none;
  background: transparent;
  padding: 8px 14px 10px;
  font-size: 14px;
  color: #6b7280;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  margin-bottom: -2px;
}
.page-tab:hover { color: #111827; }
.page-tab.active {
  color: #4338ca;
  border-bottom-color: #6366f1;
  font-weight: 600;
}

/* endpoint 徽标：等宽小字，贴在按钮/标签内，方便对照 api.http */
.endpoint {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 10px;
  color: #64748b;
  background: #f1f5f9;
  border-radius: 4px;
  padding: 1px 5px;
  white-space: nowrap;
}
.endpoint.on-primary {
  background: rgba(255, 255, 255, 0.22);
  color: #fff;
}

/* 后端实现流程链：环节间用箭头串联，LLM 环节高亮 */
.flow-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 12px;
}
.flow-label {
  font-size: 11px;
  font-weight: 600;
  color: #475569;
  margin-right: 2px;
}
.flow-arrow { color: #94a3b8; font-size: 11px; }
.flow-step {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 999px;
  padding: 2px 9px;
  font-size: 11px;
  color: #374151;
}
.flow-step.llm {
  background: #fffbeb;
  border-color: #fcd34d;
  color: #92400e;
}
.flow-step em {
  font-style: normal;
  font-size: 9px;
  font-weight: 700;
  color: #b45309;
  background: #fde68a;
  border-radius: 3px;
  padding: 0 4px;
}

.card {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 16px;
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

.retrieve-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 110px auto;
  gap: 8px;
  margin-bottom: 12px;
}
.retrieve-row input,
.retrieve-row select {
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 7px 8px;
  font-size: 13px;
}
.mode-tabs { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 12px; }
.mode-tab {
  display: flex;
  align-items: center;
  gap: 6px;
  border: 1px solid #d1d5db;
  background: #f9fafb;
  border-radius: 999px;
  padding: 5px 12px;
  font-size: 12px;
  color: #4b5563;
  cursor: pointer;
}
.mode-tab.active {
  background: #eef2ff;
  border-color: #6366f1;
  color: #4338ca;
}
.hyde-doc {
  margin: 0 0 10px;
  padding: 8px 12px;
  background: #fefce8;
  border: 1px solid #fde68a;
  border-radius: 6px;
  font-size: 12px;
  color: #92400e;
  line-height: 1.6;
}
.hyde-doc .endpoint { margin-left: 6px; }
.refs-list { margin: 0; padding-left: 18px; font-size: 12px; }
.refs-list li { margin-bottom: 10px; line-height: 1.6; }
.refs-list code { color: #6366f1; margin-right: 6px; }
.ref-score { color: #059669; margin-right: 8px; }
.ref-category {
  display: inline-block;
  background: #f1f5f9;
  color: #475569;
  border-radius: 4px;
  padding: 1px 6px;
  font-size: 11px;
}
.empty-line { color: #9ca3af; list-style: none; margin-left: -18px; }

.form-grid { display: flex; flex-direction: column; gap: 10px; }
.form-grid label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: #4b5563; }
.form-grid textarea,
.form-grid input {
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 7px 8px;
  font-size: 13px;
  font-family: inherit;
}
.doc-actions { display: flex; justify-content: flex-end; }

.refs-block { margin-bottom: 10px; }
.refs-title {
  font-size: 12px;
  color: #374151;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  gap: 6px;
}
.refs-title span { color: #9ca3af; }
.rag-actions { margin: 0; }
</style>
