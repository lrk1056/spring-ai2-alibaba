<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/courses'
import KnowledgePanel from '../components/class20/KnowledgePanel.vue'
import QueryPanel from '../components/class20/QueryPanel.vue'
import SearchPanel from '../components/class20/SearchPanel.vue'
import type { VectorDocument } from '../components/class20/types'

/** 页面顶层标签：查询台 / 知识库 / 检索测试 */
type PageTab = 'query' | 'knowledge' | 'search'
type ToastType = 'success' | 'error' | 'warn' | 'info'

interface ToastItem {
  id: number
  text: string
  type: ToastType
}

const pageTabs: { tab: PageTab; label: string; endpoint: string }[] = [
  { tab: 'query', label: '查询台', endpoint: 'POST /nl2sql/simple · /nl2sql/chat' },
  { tab: 'knowledge', label: '知识库', endpoint: '/nl2sql/vector/*' },
  { tab: 'search', label: '检索测试', endpoint: 'POST /nl2sql/vector/search' }
]

const activeTab = ref<PageTab>('query')
const tables = ref<string[]>([])
const documents = ref<VectorDocument[]>([])
const loading = ref(false)
const loadError = ref('')
const initingAll = ref(false)
const toasts = ref<ToastItem[]>([])
let toastSeq = 0

const schemaDocs = computed(() => documents.value.filter(doc => doc.vectorType === 'schema'))
const evidenceDocs = computed(() => documents.value.filter(doc => doc.vectorType === 'evidence'))
const ready = computed(() => schemaDocs.value.length > 0)

const statusPill = computed(() => {
  if (loadError.value) return { cls: 'err', text: '服务不可用' }
  if (!tables.value.length) return { cls: 'warn', text: '正在检查向量库…' }
  if (!ready.value) return { cls: 'warn', text: '未初始化表结构' }
  return {
    cls: 'ok',
    text: `已就绪 · ${schemaDocs.value.length}/${tables.value.length} 张表 · ${evidenceDocs.value.length} 条知识`
  }
})

function toast(message: string, type: ToastType = 'info') {
  const id = ++toastSeq
  toasts.value.push({ id, text: message, type })
  window.setTimeout(() => {
    toasts.value = toasts.value.filter(item => item.id !== id)
  }, 3200)
}

async function refreshState(silent = true) {
  loading.value = true
  try {
    const [tableRes, docRes] = await Promise.all([
      api.nl2sql.get<string[]>('/nl2sql/vector/tables'),
      api.nl2sql.get<VectorDocument[]>('/nl2sql/vector/documents')
    ])
    tables.value = tableRes.data
    documents.value = docRes.data
    loadError.value = ''
    if (!silent) toast('向量库状态已刷新', 'success')
  } catch (e) {
    loadError.value = (e as Error).message
    toast('加载向量库状态失败：' + loadError.value, 'error')
  } finally {
    loading.value = false
  }
}

/** 未就绪横幅：把示例库全部表一次性写入向量库 */
async function initAll() {
  if (initingAll.value || !tables.value.length) return
  initingAll.value = true
  try {
    const res = await api.nl2sql.post<{ tables: number; message: string }>('/nl2sql/vector/init', null, {
      params: { tables: tables.value.map(table => table.toLowerCase()).join(',') }
    })
    toast(`${res.data.message}，共 ${res.data.tables} 张表`, 'success')
    await refreshState()
  } catch (e) {
    toast('写入失败：' + (e as Error).message, 'error')
  } finally {
    initingAll.value = false
  }
}

onMounted(() => refreshState())
</script>

<template>
  <div class="view nl2sql-view">
    <!-- 状态栏：任何标签页下都能看到向量库是否就绪 -->
    <section class="status-bar">
      <span class="pill" :class="statusPill.cls">{{ statusPill.text }}</span>
      <div class="status-actions">
        <button class="btn small" type="button" :disabled="loading" @click="refreshState(false)">
          {{ loading ? '刷新中…' : '刷新状态' }}
        </button>
      </div>
    </section>

    <!-- 顶层标签页 -->
    <nav class="page-tabs">
      <button
        v-for="item in pageTabs"
        :key="item.tab"
        class="page-tab"
        :class="{ active: activeTab === item.tab }"
        type="button"
        @click="activeTab = item.tab"
      >
        <span class="page-tab-label">{{ item.label }}</span>
        <span class="endpoint">{{ item.endpoint }}</span>
      </button>
    </nav>

    <!-- 未就绪引导：只在查询台展示 -->
    <section v-if="activeTab === 'query' && !ready && tables.length && !loadError" class="banner">
      <div>
        <strong>向量库还没有表结构</strong>
        <p>
          模型需要先知道库里有哪些表、哪些字段，才能写出正确的 SQL。
          把示例库的 {{ tables.length }} 张表写入向量库（首次调用会请求 embedding 接口）。
        </p>
      </div>
      <button class="btn primary small" type="button" :disabled="initingAll" @click="initAll">
        {{ initingAll ? '正在写入…' : `一键初始化 ${tables.length} 张表` }}
      </button>
    </section>

    <!-- 三个面板用 v-show 切换：来回切标签时保留输入与结果 -->
    <QueryPanel v-show="activeTab === 'query'" :ready="ready" @toast="toast" />
    <KnowledgePanel
      v-show="activeTab === 'knowledge'"
      :tables="tables"
      :documents="documents"
      @refresh="refreshState()"
      @toast="toast"
    />
    <SearchPanel v-show="activeTab === 'search'" @toast="toast" />

    <!-- 轻提示 -->
    <div class="toast-stack" aria-live="polite">
      <div v-for="item in toasts" :key="item.id" class="toast-item" :class="item.type">
        {{ item.text }}
      </div>
    </div>
  </div>
</template>

<style scoped>
.status-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 10px 14px;
  margin-bottom: 12px;
}
.pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.pill::before {
  content: '';
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}
.pill.ok { color: #12925a; background: #e7f8ef; }
.pill.warn { color: #a86400; background: #fff4e0; }
.pill.err { color: #d64545; background: #fdecec; }
.status-actions { display: flex; gap: 8px; }

.page-tabs {
  display: flex;
  gap: 6px;
  margin-bottom: 14px;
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
.page-tab.active { color: #4338ca; border-bottom-color: #6366f1; font-weight: 600; }
.endpoint {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 10px;
  color: #64748b;
  background: #f1f5f9;
  border-radius: 4px;
  padding: 1px 5px;
  white-space: nowrap;
}

.banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 16px;
  margin-bottom: 14px;
  border-radius: 10px;
  background: #fff4e0;
  border: 1px solid #ffe2b8;
}
.banner strong { display: block; color: #7a4a00; font-size: 14px; }
.banner p { margin: 2px 0 0; color: #8a6324; font-size: 12.5px; }

.toast-stack {
  position: fixed;
  top: 74px;
  right: 22px;
  z-index: 100;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.toast-item {
  min-width: 210px;
  max-width: 340px;
  padding: 10px 14px;
  border-radius: 9px;
  font-size: 12.5px;
  background: #1f2d3d;
  color: #fff;
  box-shadow: 0 8px 22px rgba(15, 27, 45, 0.18);
}
.toast-item.success { background: #0f7a4a; }
.toast-item.error { background: #b93a3a; }
.toast-item.warn { background: #8a5400; }
</style>
