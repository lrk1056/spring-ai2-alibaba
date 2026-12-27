<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import EndpointTag from '../components/EndpointTag.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import MermaidDiagram from '../components/MermaidDiagram.vue'
import { agentChains } from '../data/agentChains'

interface GraphItem {
  name: string
  description: string
}

interface GraphView {
  name: string
  type: string
  content: string
}

type PageTab = 'mermaid' | 'studio'
type ViewTab = 'preview' | 'source'

const tab = ref<PageTab>('mermaid')
const viewTab = ref<ViewTab>('preview')
const graphs = ref<GraphItem[]>([])
const selectedName = ref('')
const selectedType = ref<'MERMAID' | 'PLANTUML'>('MERMAID')
const graphView = ref<GraphView | null>(null)
const loading = ref(false)
const errorMsg = ref('')
const copied = ref(false)

/** Studio 内置调试台直接访问后端 8107 端口（其静态资源与接口都是根路径） */
const studioUrl = computed(() => `${window.location.protocol}//${window.location.hostname}:8107/chatui`)

const currentDescription = computed(
  () => graphs.value.find(g => g.name === selectedName.value)?.description || ''
)

async function loadGraphs() {
  loading.value = true
  errorMsg.value = ''
  try {
    const res = await fetch('/api/class27/graph/list')
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data: GraphItem[] = await res.json()
    graphs.value = data
    if (!selectedName.value && data.length > 0) {
      selectedName.value = data[0].name
    }
    if (selectedName.value) {
      await loadRepresentation()
    }
  } catch (e) {
    errorMsg.value = `加载图列表失败（请确认 8107 服务已启动）：${(e as Error).message}`
  } finally {
    loading.value = false
  }
}

async function loadRepresentation() {
  if (!selectedName.value || loading.value) return
  loading.value = true
  errorMsg.value = ''
  copied.value = false
  viewTab.value = 'preview'
  try {
    const query = `name=${encodeURIComponent(selectedName.value)}&type=${selectedType.value}`
    const res = await fetch(`/api/class27/graph/representation?${query}`)
    if (!res.ok) {
      const text = await res.text()
      throw new Error(text || `HTTP ${res.status}`)
    }
    graphView.value = await res.json()
  } catch (e) {
    graphView.value = null
    errorMsg.value = `导出图失败：${(e as Error).message}`
  } finally {
    loading.value = false
  }
}

async function copySource() {
  if (!graphView.value?.content) return
  try {
    await navigator.clipboard.writeText(graphView.value.content)
    copied.value = true
    setTimeout(() => (copied.value = false), 1800)
  } catch {
    errorMsg.value = '复制失败，请手动选中源码复制'
  }
}

function openStudio() {
  window.open(studioUrl.value, '_blank', 'noopener')
}

onMounted(loadGraphs)
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
        <section class="page-intro">
          <p>
            Spring AI Alibaba 的图结构可以直接导出为流程图：后端返回 <code>GraphRepresentation</code>，用 <code>content()</code> 取出 Mermaid 文本。本页后端同时定义了自建
            <code>StateGraph</code>（<code>article_workflow</code>）、<code>ReactAgent</code>（<code>mermaid_react_agent</code>）和
            <code>SequentialAgent</code>（<code>article_agent</code>）三种图，并引入 <code>spring-ai-alibaba-studio</code>
            自动装配 Studio 调试台。
          </p>
        </section>

        <nav class="graph-tabs">
          <button
            type="button"
            class="graph-tab"
            :class="{ active: tab === 'mermaid' }"
            @click="tab = 'mermaid'"
          >
            <span>Mermaid 渲染（自研）</span>
            <span class="graph-tab-ep">GET /graph/representation</span>
          </button>
          <button
            type="button"
            class="graph-tab"
            :class="{ active: tab === 'studio' }"
            @click="tab = 'studio'"
          >
            <span>Studio 调试台</span>
            <span class="graph-tab-ep">GET /chatui</span>
          </button>
        </nav>

        <template v-if="tab === 'mermaid'">
          <div class="agent-card">
            <div class="agent-card-head">
              <div class="agent-card-title">
                图结构导出
                <span class="agent-card-sub">后端导出 Mermaid / PlantUML 文本，前端用 mermaid 依赖渲染</span>
              </div>
              <EndpointTag
                method="GET"
                path="/graph/representation"
                port="8107"
                proxy="/api/class27/graph/representation"
                desc="按图名导出 MERMAID 或 PLANTUML 文本"
              />
            </div>

            <div class="graph-controls">
              <label class="graph-select">
                <span>选择图</span>
                <select v-model="selectedName" :disabled="loading" @change="loadRepresentation">
                  <option v-for="g in graphs" :key="g.name" :value="g.name">
                    {{ g.name }} — {{ g.description }}
                  </option>
                </select>
              </label>
              <label class="type-select">
                <span>导出格式</span>
                <select v-model="selectedType" :disabled="loading" @change="loadRepresentation">
                  <option value="MERMAID">MERMAID</option>
                  <option value="PLANTUML">PLANTUML</option>
                </select>
              </label>
              <div class="graph-actions">
                <button class="btn" :disabled="loading" @click="loadGraphs">
                  {{ loading ? '加载中…' : '刷新图列表' }}
                </button>
                <button class="btn primary" :disabled="loading || !selectedName" @click="loadRepresentation">
                  重新导出
                </button>
              </div>
            </div>
            <p v-if="currentDescription" class="graph-desc">{{ currentDescription }}</p>
          </div>

          <p v-if="errorMsg" class="error-tip">
            <span>❌ {{ errorMsg }}</span>
            <button type="button" aria-label="关闭" @click="errorMsg = ''">×</button>
          </p>

          <div v-if="graphView" class="agent-card">
            <div class="agent-card-head">
              <div class="agent-card-title">
                {{ viewTab === 'preview' ? '流程图预览' : '图定义源码' }}
                <span class="agent-card-sub">{{ graphView.name }} · {{ graphView.type }} · {{ graphView.content.length }} 字符</span>
              </div>
              <div class="view-tabs">
                <button
                  type="button"
                  class="view-tab"
                  :class="{ active: viewTab === 'preview' }"
                  @click="viewTab = 'preview'"
                >
                  预览
                </button>
                <button
                  type="button"
                  class="view-tab"
                  :class="{ active: viewTab === 'source' }"
                  @click="viewTab = 'source'"
                >
                  源码
                </button>
                <button class="btn small" type="button" @click="copySource">{{ copied ? '已复制' : '复制源码' }}</button>
              </div>
            </div>
            <div v-show="viewTab === 'preview'" class="graph-preview">
              <MermaidDiagram v-if="graphView.type === 'MERMAID'" :code="graphView.content" />
              <div v-else class="plantuml-tip">
                PlantUML 前端没有纯 JS 渲染器，这里展示源码，可复制到 PlantUML 工具或服务端渲染查看。
                <pre class="graph-source">{{ graphView.content }}</pre>
              </div>
            </div>
            <div v-show="viewTab === 'source'">
              <pre class="graph-source">{{ graphView.content }}</pre>
            </div>
          </div>
        </template>

        <template v-else>
          <div class="agent-card">
            <div class="agent-card-head">
              <div class="agent-card-title">
                Studio 内置调试台
                <span class="agent-card-sub">spring-ai-alibaba-studio 自动装配的 Next.js 调试界面</span>
              </div>
              <EndpointTag
                method="GET"
                path="/chatui"
                port="8107"
                proxy="/chatui"
                desc="Studio 内置调试台入口（直接访问后端 8107）"
              />
            </div>
            <div class="studio-bar">
              <span class="studio-url">{{ studioUrl }}</span>
              <div class="studio-actions">
                <button class="btn primary" type="button" @click="openStudio">新窗口打开 Studio</button>
                <button class="btn" type="button" @click="tab = 'mermaid'">返回 Mermaid 渲染</button>
              </div>
            </div>
            <p class="graph-desc">
              Studio 自动装配了 <code>GET /list-apps</code>、<code>GET /list-graphs</code>、
              <code>GET /graphs/{name}/representation</code>、<code>POST /run_sse</code>、<code>POST /graph_run_sse</code> 等接口；
              如果页面内 iframe 无法显示，请点击「新窗口打开 Studio」。
            </p>
          </div>

          <div class="agent-card studio-frame-card">
            <iframe
              :src="studioUrl"
              class="studio-frame"
              title="Spring AI Alibaba Studio"
            ></iframe>
          </div>
        </template>
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class27" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.graph-tabs { display: flex; gap: 8px; margin: 12px 0; flex-wrap: wrap; }
.graph-tab {
  display: flex; flex-direction: column; align-items: flex-start; gap: 2px;
  border: 1px solid #d1d5db; background: #fff; color: #374151;
  padding: 8px 14px; border-radius: 8px; cursor: pointer; font-size: 13px;
}
.graph-tab:hover { background: #f3f4f6; }
.graph-tab.active { background: #2563eb; border-color: #2563eb; color: #fff; }
.graph-tab-ep { font-size: 10px; opacity: .75; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }

.graph-controls { display: flex; gap: 12px; flex-wrap: wrap; align-items: flex-end; }
.graph-controls label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: #6b7280; }
.graph-controls label.graph-select { flex: 1 1 420px; min-width: 260px; }
.graph-controls label.type-select { flex: 0 0 130px; min-width: 0; }
.graph-controls select {
  border: 1px solid #d1d5db; border-radius: 6px; padding: 8px 10px;
  font-size: 13px; font-family: inherit; background: #fff;
}
.graph-actions { display: flex; gap: 8px; }
.graph-desc { margin: 10px 0 0; font-size: 12px; color: #6b7280; line-height: 1.7; }
.graph-desc code { background: #f3f4f6; padding: 1px 5px; border-radius: 4px; }

.graph-preview { padding: 4px 0; max-height: 560px; overflow-y: auto; }
.graph-preview :deep(.mermaid-canvas svg) { max-height: 520px; }
.view-tabs { display: flex; align-items: center; gap: 6px; }
.view-tab {
  border: 1px solid #d1d5db; background: #f9fafb; color: #4b5563;
  padding: 4px 12px; border-radius: 999px; font-size: 12px; cursor: pointer;
}
.view-tab:hover { background: #f3f4f6; }
.view-tab.active { background: #2563eb; border-color: #2563eb; color: #fff; }
.graph-source {
  margin: 0; padding: 12px; background: #0f172a; color: #e2e8f0;
  border-radius: 8px; font-size: 12px; line-height: 1.6;
  overflow-x: auto; white-space: pre; font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.plantuml-tip { font-size: 12px; color: #6b7280; line-height: 1.7; }
.plantuml-tip .graph-source { margin-top: 8px; }

.studio-bar { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.studio-url { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; color: #1f2937; background: #f3f4f6; padding: 6px 10px; border-radius: 6px; }
.studio-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.studio-frame-card { padding: 8px; }
.studio-frame { width: 100%; height: 680px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fff; }
</style>
