<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { api } from '../../api/courses'
import { EVIDENCE_TYPES, type VectorDocument } from './types'

const props = defineProps<{
  tables: string[]
  documents: VectorDocument[]
}>()
const emit = defineEmits<{
  (e: 'refresh'): void
  (e: 'toast', message: string, type?: 'success' | 'error' | 'warn'): void
}>()

// ---------------------------------------------------------------- 表结构
const selected = ref<Set<string>>(new Set())
const initing = ref(false)
let selectionInitialized = false

// 表列表加载/刷新时：首次默认全选，之后只保留仍然存在的表
watch(
  () => props.tables,
  tables => {
    if (!tables.length) return
    const names = tables.map(table => table.toLowerCase())
    if (!selectionInitialized) {
      selected.value = new Set(names)
      selectionInitialized = true
      return
    }
    const existing = new Set(names)
    const next = new Set<string>()
    selected.value.forEach(name => {
      if (existing.has(name)) next.add(name)
    })
    selected.value = next
  },
  { immediate: true }
)

const schemaDocs = computed(() => props.documents.filter(doc => doc.vectorType === 'schema'))
const evidenceDocs = computed(() => props.documents.filter(doc => doc.vectorType === 'evidence'))
const ingestedIds = computed(() => new Set(schemaDocs.value.map(doc => doc.id)))
const selectedCount = computed(() => selected.value.size)

function isSelected(table: string) {
  return selected.value.has(table.toLowerCase())
}

function toggleTable(table: string) {
  const name = table.toLowerCase()
  const next = new Set(selected.value)
  if (next.has(name)) next.delete(name)
  else next.add(name)
  selected.value = next
}

function selectAll() {
  selected.value = new Set(props.tables.map(table => table.toLowerCase()))
}

function clearSelection() {
  selected.value = new Set()
}

async function initSchema(tables: string[]) {
  if (initing.value) return
  if (!tables.length) {
    emit('toast', '请至少选择一张表', 'warn')
    return
  }
  initing.value = true
  try {
    // 多个表名用逗号拼接，后端以 List<String> 接收 query 参数
    const res = await api.nl2sql.post<{ tables: number; message: string }>('/nl2sql/vector/init', null, {
      params: { tables: tables.join(',') }
    })
    emit('toast', `${res.data.message}，共 ${res.data.tables} 张表`, 'success')
    emit('refresh')
  } catch (e) {
    emit('toast', '写入失败：' + (e as Error).message, 'error')
  } finally {
    initing.value = false
  }
}

async function removeSchema(docId: string) {
  try {
    await api.nl2sql.post('/nl2sql/vector/delete', null, { params: { id: docId } })
    emit('toast', '已移出向量库：' + docId, 'success')
    emit('refresh')
  } catch (e) {
    emit('toast', '移出失败：' + (e as Error).message, 'error')
  }
}

// ---------------------------------------------------------------- 业务知识
const evTitle = ref('')
const evType = ref('term')
const evContent = ref('')
const evError = ref(false)
const adding = ref(false)
const pendingDeleteId = ref('')
const deletingId = ref('')
let pendingTimer: number | undefined

function fillSample() {
  evTitle.value = '订单状态与销量口径'
  evType.value = 'metric'
  evContent.value =
    'order.status 取值 PAID/SHIPPED/COMPLETED/CANCELLED；统计销售额与销量时只统计 COMPLETED 订单，CANCELLED 不计入；销量按 order_items.quantity 求和。'
  evError.value = false
}

async function submitEvidence() {
  if (!evContent.value.trim()) {
    evError.value = true
    return
  }
  evError.value = false
  if (adding.value) return
  adding.value = true
  try {
    const res = await api.nl2sql.post<{ added: number; message: string }>('/nl2sql/vector/evidence', [
      {
        title: evTitle.value.trim(),
        evidenceType: evType.value,
        content: evContent.value.trim()
      }
    ])
    emit('toast', `${res.data.message}，共 ${res.data.added} 条`, 'success')
    evTitle.value = ''
    evContent.value = ''
    emit('refresh')
  } catch (e) {
    emit('toast', '写入失败：' + (e as Error).message, 'error')
  } finally {
    adding.value = false
  }
}

/** 第一次点击进入待确认态，3 秒内再点一次才真正删除 */
function requestDelete(docId: string) {
  if (pendingDeleteId.value !== docId) {
    pendingDeleteId.value = docId
    window.clearTimeout(pendingTimer)
    pendingTimer = window.setTimeout(() => {
      if (pendingDeleteId.value === docId) pendingDeleteId.value = ''
    }, 3000)
    return
  }
  confirmDelete(docId)
}

async function confirmDelete(docId: string) {
  window.clearTimeout(pendingTimer)
  deletingId.value = docId
  try {
    await api.nl2sql.post('/nl2sql/vector/delete', null, { params: { id: docId } })
    pendingDeleteId.value = ''
    emit('toast', '已删除该条知识', 'success')
    emit('refresh')
  } catch (e) {
    emit('toast', '删除失败：' + (e as Error).message, 'error')
  } finally {
    deletingId.value = ''
  }
}

function evidenceTypeMeta(type?: string | null) {
  return EVIDENCE_TYPES[type || ''] || { label: '业务知识', cls: 'term' }
}

onBeforeUnmount(() => window.clearTimeout(pendingTimer))
</script>

<template>
  <div class="knowledge-view">
    <!-- 表结构 -->
    <section class="card">
      <div class="card-head">
        <div>
          <h4>表结构</h4>
          <p class="hint">
            一张表一条文档，包含字段类型、主键、外键与注释；重复写入按表名覆盖。
            <code class="ep">POST /nl2sql/vector/init</code>
          </p>
        </div>
        <div class="actions">
          <button class="btn small" type="button" @click="selectAll">全选</button>
          <button class="btn small" type="button" @click="clearSelection">清空</button>
          <button
            class="btn primary small"
            type="button"
            :disabled="initing || selectedCount === 0"
            @click="initSchema(Array.from(selected))"
          >
            {{ initing ? '写入中…' : `写入向量库（${selectedCount}）` }}
          </button>
        </div>
      </div>

      <p v-if="!tables.length" class="empty-small">没有读取到业务表</p>
      <div v-else class="table-cards">
        <div
          v-for="table in tables"
          :key="table"
          class="table-card"
          :class="{ selected: isSelected(table) }"
          role="button"
          tabindex="0"
          @click="toggleTable(table)"
          @keydown.enter="toggleTable(table)"
        >
          <span class="tcheck">✓</span>
          <div class="tinfo">
            <div class="tname">{{ table.toLowerCase() }}</div>
            <div class="tmeta" :class="{ ingested: ingestedIds.has('schema:' + table.toLowerCase()) }">
              {{ ingestedIds.has('schema:' + table.toLowerCase()) ? '已入库' : '未入库' }}
            </div>
          </div>
          <button
            v-if="ingestedIds.has('schema:' + table.toLowerCase())"
            class="link-btn danger"
            type="button"
            @click.stop="removeSchema('schema:' + table.toLowerCase())"
          >
            移出
          </button>
        </div>
      </div>
    </section>

    <!-- 业务知识 -->
    <div class="knowledge-grid">
      <section class="card">
        <div class="card-head">
          <div>
            <h4>业务知识</h4>
            <p class="hint">
              指标口径、枚举值、查询规则、示例 SQL，随问题召回并拼进提示词。
              <code class="ep">/nl2sql/vector/evidence · /documents</code>
            </p>
          </div>
        </div>

        <p v-if="!evidenceDocs.length" class="empty-small">
          还没有业务知识。右侧填一条，或点「填入示例」试试。
        </p>
        <div v-for="doc in evidenceDocs" :key="doc.id" class="ev-item">
          <div class="ev-head">
            <span class="tag" :class="evidenceTypeMeta(doc.evidenceType).cls">
              {{ evidenceTypeMeta(doc.evidenceType).label }}
            </span>
            <strong>{{ doc.title }}</strong>
            <button
              class="link-btn"
              :class="pendingDeleteId === doc.id ? 'danger' : 'muted'"
              type="button"
              :disabled="deletingId === doc.id"
              @click="requestDelete(doc.id)"
            >
              {{ deletingId === doc.id ? '删除中…' : pendingDeleteId === doc.id ? '确认删除' : '删除' }}
            </button>
          </div>
          <p class="ev-text">{{ doc.text }}</p>
        </div>
      </section>

      <section class="card form-card">
        <h4>新增知识</h4>
        <label>
          标题
          <input v-model="evTitle" maxlength="60" placeholder="例如：订单状态取值" />
        </label>
        <label>
          类型
          <select v-model="evType">
            <option value="term">业务术语</option>
            <option value="metric">指标口径</option>
            <option value="rule">查询规则</option>
            <option value="sql">示例 SQL</option>
          </select>
        </label>
        <label>
          内容
          <textarea
            v-model="evContent"
            placeholder="一条知识说清一个事实，例如：order.status 取值 PAID/SHIPPED/COMPLETED/CANCELLED；统计销售额时只算 COMPLETED。"
            @input="evError = false"
          ></textarea>
        </label>
        <p v-if="evError" class="form-error">请先填写知识内容</p>
        <div class="form-foot">
          <button class="btn small" type="button" @click="fillSample">填入示例</button>
          <button class="btn primary small" type="button" :disabled="adding" @click="submitEvidence">
            {{ adding ? '写入中…' : '写入知识库' }}
          </button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.knowledge-view { display: flex; flex-direction: column; gap: 16px; }
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 16px 18px; }
.card-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.card-head h4, .form-card h4 { margin: 0; font-size: 15px; }
.hint { margin: 4px 0 0; font-size: 12px; color: #94a3b8; }
.ep { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 10.5px; color: #64748b; background: #f1f5f9; border-radius: 4px; padding: 1px 5px; white-space: nowrap; }
.actions { display: flex; gap: 8px; flex-wrap: wrap; }

.table-cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(170px, 1fr)); gap: 10px; }
.table-card {
  display: flex; align-items: flex-start; gap: 9px; padding: 10px 12px;
  border: 1px solid #e5e7eb; border-radius: 9px; background: #fbfdff; cursor: pointer;
  user-select: none;
}
.table-card:hover { border-color: #b9d0ff; }
.table-card.selected { border-color: #2563eb; background: #f4f8ff; }
.tcheck {
  width: 16px; height: 16px; border-radius: 4px; border: 1.5px solid #c2d2ea; flex: none; margin-top: 2px;
  display: grid; place-items: center; font-size: 11px; color: transparent; background: #fff;
}
.table-card.selected .tcheck { background: #2563eb; border-color: #2563eb; color: #fff; }
.tinfo { flex: 1; min-width: 0; }
.tname { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 13px; font-weight: 600; color: #1f2937; }
.tmeta { font-size: 11px; color: #94a3b8; margin-top: 1px; }
.tmeta.ingested { color: #12925a; }
.link-btn { border: none; background: none; padding: 0; font-size: 12px; cursor: pointer; }
.link-btn.danger { color: #dc2626; }
.link-btn.muted { color: #94a3b8; }
.link-btn:hover:not(:disabled) { text-decoration: underline; }
.link-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.empty-small { margin: 6px 0; font-size: 12.5px; color: #94a3b8; }

.knowledge-grid { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: 16px; align-items: start; }
.ev-item { padding: 11px 0; border-bottom: 1px solid #f1f5f9; }
.ev-item:first-of-type { padding-top: 0; }
.ev-item:last-child { border-bottom: none; padding-bottom: 0; }
.ev-head { display: flex; align-items: center; gap: 7px; margin-bottom: 4px; }
.ev-head strong { flex: 1; font-size: 13px; color: #1f2937; }
.ev-text { margin: 0; font-size: 12.5px; color: #475569; line-height: 1.7; word-break: break-word; }
.tag { padding: 1px 7px; border-radius: 4px; font-size: 11px; font-weight: 600; white-space: nowrap; }
.tag.term { color: #1f5eff; background: #e8efff; }
.tag.metric { color: #6b3fd6; background: #f1ebff; }
.tag.rule { color: #a86400; background: #fff2dc; }
.tag.sql { color: #0b7a75; background: #e2f6f4; }

.form-card label { display: block; font-size: 12px; color: #64748b; margin-top: 12px; }
.form-card label:first-of-type { margin-top: 10px; }
.form-card input, .form-card select, .form-card textarea {
  width: 100%; margin-top: 5px; padding: 8px 10px; border: 1px solid #d1d5db;
  border-radius: 7px; font-family: inherit; font-size: 13px; color: #1f2937; background: #fbfdff;
  outline: none; box-sizing: border-box;
}
.form-card textarea { min-height: 84px; resize: vertical; line-height: 1.65; }
.form-card input:focus, .form-card select:focus, .form-card textarea:focus { border-color: #2563eb; box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12); }
.form-error { margin: 6px 0 0; font-size: 12px; color: #dc2626; }
.form-foot { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-top: 14px; }

@media (max-width: 1100px) {
  .knowledge-grid { grid-template-columns: 1fr; }
}
</style>
