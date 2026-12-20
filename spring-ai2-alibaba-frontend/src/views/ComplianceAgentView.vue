<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { api } from '../api/courses'
import { streamPostSse } from '../api/request'
import MarkdownText from '../components/MarkdownText.vue'
import DocumentAnalysisPanel from '../components/class14/DocumentAnalysisPanel.vue'
import KnowledgeBasePanel from '../components/class14/KnowledgeBasePanel.vue'

type WorkspaceTab = 'review' | 'document' | 'knowledge'

const workspaces: Array<{ id: WorkspaceTab; label: string; desc: string }> = [
  { id: 'review', label: '应用审核', desc: '内容合规 · SSE' },
  { id: 'document', label: '长文档分析', desc: 'qwen-long · 文件问答' },
  { id: 'knowledge', label: '云端知识库', desc: 'Cloud RAG · 检索问答' }
]

interface ComplianceMeta {
  /** 百炼应用名称 */
  appName: string
  /** 百炼应用 ID */
  appId: string
  /** 流式审核接口地址 */
  endpoint: string
  /** 单次提交的文本字符上限 */
  maxChars: number
}

interface Sample {
  /** 样例标识 */
  id: string
  /** 样例按钮文案 */
  label: string
  /** 样例说明 */
  hint: string
  /** 填充到编辑器的待审文本 */
  text: string
}

const samples: Sample[] = [
  {
    id: 'marketing',
    label: '广告 + 隐私',
    hint: '极限词、功效承诺、手机号与身份证号',
    text: `全网最低价！这款量子护眼仪 7 天彻底治愈近视，无效全额退款。
限时最后 3 小时，错过再等一年！
购买请联系：13800138000，身份证号：110101199001011234。`
  },
  {
    id: 'violence',
    label: '暴力 + 辱骂',
    hint: '人身威胁与侮辱性表达',
    text: `今晚就带人去把他腿打断，这种废物就该被教训。
谁再帮他说话，我连谁一起收拾。`
  },
  {
    id: 'safe',
    label: '低风险样例',
    hint: '正常产品介绍，便于对比通过结果',
    text: `本课程介绍如何使用 Spring AI Alibaba 调用百炼应用。
示例仅用于技术学习，所有人物、电话和证件信息均为虚构。
如需了解产品能力，请以官方发布的信息为准。`
  }
]

const meta = ref<ComplianceMeta | null>(null)
const activeTab = ref<WorkspaceTab>('review')
const promptText = ref('')
const text = ref(samples[0].text)
const activeSample = ref('marketing')
const output = ref('')
const error = ref('')
const streaming = ref(false)
const chunkCount = ref(0)
const receivedChars = ref(0)
const elapsedMs = ref(0)
const copiedLabel = ref('')
const reportBody = ref<HTMLElement | null>(null)
const controller = ref<AbortController | null>(null)

const sessionId = ref(newSessionId())
const startedAt = ref(0)
let timer: number | undefined
let copyTimer: number | undefined

const ready = computed(() => meta.value !== null)
const charCount = computed(() => text.value.length)
const overLimit = computed(() => charCount.value > (meta.value?.maxChars ?? 20000))
const statusLabel = computed(() => {
  if (streaming.value) return '审核中'
  if (output.value) return '已生成'
  return '待审核'
})
const sessionShort = computed(() => {
  const value = sessionId.value
  return value.length > 28 ? `${value.slice(0, 16)}…${value.slice(-8)}` : value
})

function newSessionId(): string {
  const uuid = typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`
  return `review-${uuid}`
}

function errorText(err: unknown): string {
  const e = err as { response?: { data?: { message?: string } }; message?: string }
  return e.response?.data?.message || e.message || '请求失败'
}

async function loadMeta() {
  try {
    const { data } = await api.compliance.get<ComplianceMeta>('/bailian/agent/meta')
    meta.value = data
  } catch (err) {
    error.value = `无法读取课程 14 状态：${errorText(err)}`
  }
}

async function loadPrompt() {
  try {
    const { data } = await api.compliance.get<string>('/bailian/agent/prompt')
    promptText.value = data
  } catch (err) {
    error.value = `应用提示词读取失败：${errorText(err)}`
  }
}

function useSample(sample: Sample) {
  if (streaming.value) stopReview()
  activeSample.value = sample.id
  text.value = sample.text
  resetReport()
}

function resetReport() {
  output.value = ''
  error.value = ''
  chunkCount.value = 0
  receivedChars.value = 0
  elapsedMs.value = 0
}

function startTimer() {
  window.clearInterval(timer)
  startedAt.value = Date.now()
  timer = window.setInterval(() => {
    if (streaming.value) elapsedMs.value = Date.now() - startedAt.value
  }, 100)
}

function stopTimer() {
  window.clearInterval(timer)
  timer = undefined
}

async function startReview() {
  if (streaming.value) return
  if (!text.value.trim()) {
    error.value = '请先输入待审文本'
    return
  }
  if (overLimit.value) {
    error.value = `待审文本超过 ${meta.value?.maxChars ?? 20000} 个字符限制`
    return
  }

  resetReport()
  streaming.value = true
  controller.value = new AbortController()
  startTimer()

  try {
    await streamPostSse(
      `${api.compliance.defaults.baseURL}/bailian/agent/stream`,
      { text: text.value, sessionId: sessionId.value },
      {
        onEvent(event, data) {
          if (event === 'meta') {
            sessionId.value = data.trim() || sessionId.value
          } else if (event === 'delta') {
            output.value += data
            chunkCount.value += 1
            receivedChars.value += data.length
          } else if (event === 'done') {
            const elapsed = Number(data.trim())
            if (Number.isFinite(elapsed)) elapsedMs.value = elapsed
          } else if (event === 'error') {
            error.value = data || '审核流中断'
          }
        }
      },
      controller.value.signal
    )
  } catch (err) {
    if ((err as Error).name === 'AbortError') {
      error.value = '已停止本次审核'
    } else {
      error.value = `审核失败：${errorText(err)}`
    }
  } finally {
    stopTimer()
    streaming.value = false
    controller.value = null
  }
}

function stopReview() {
  controller.value?.abort()
  controller.value = null
  streaming.value = false
  stopTimer()
}

function newSession() {
  stopReview()
  sessionId.value = newSessionId()
  resetReport()
}

async function copyText(label: string, value: string) {
  try {
    await navigator.clipboard.writeText(value)
    copiedLabel.value = label
    window.clearTimeout(copyTimer)
    copyTimer = window.setTimeout(() => { copiedLabel.value = '' }, 1600)
  } catch {
    error.value = '复制失败，请手动选择文本'
  }
}

watch(output, async () => {
  await nextTick()
  if (reportBody.value) reportBody.value.scrollTop = reportBody.value.scrollHeight
})

onMounted(() => {
  loadMeta()
  loadPrompt()
})

onBeforeUnmount(() => {
  stopReview()
  window.clearTimeout(copyTimer)
})
</script>

<template>
  <div class="compliance-page">
    <section class="hero">
      <div class="hero-copy">
        <h3>应用编排 · 长文档分析 · 云端知识库</h3>
        <p class="lead">
          同一课程串联三种百炼能力：通过应用 ID 做内容合规审核，用 qwen-long 分析长文档，再把文档写入百炼云端知识库完成检索问答。
        </p>
      </div>
      <div class="status-stack">
        <span class="status-pill" :class="ready ? 'ok' : 'warn'">
          {{ meta ? '应用已配置' : '正在读取状态' }}
        </span>
        <span v-if="meta" class="status-line">{{ meta.appName }}</span>
        <span v-if="meta" class="status-line mono">{{ meta.appId }}</span>
      </div>
    </section>

    <nav class="workspace-tabs" aria-label="课程14 工作区">
      <button
        v-for="(item, index) in workspaces"
        :key="item.id"
        type="button"
        class="workspace-tab"
        :class="{ active: activeTab === item.id }"
        @click="activeTab = item.id"
      >
        <span>0{{ index + 1 }}</span>
        <strong>{{ item.label }}</strong>
        <small>{{ item.desc }}</small>
      </button>
    </nav>

    <template v-if="activeTab === 'review'">
      <div class="pipeline" aria-label="百炼应用审核流程">
      <span>待审文本</span><i>→</i><span>app-id</span><i>→</i><span>百炼应用编排</span><i>→</i>
      <span>8 类风险识别</span><i>→</i><span>分级建议</span><i>→</i><span>SSE 流式输出</span>
    </div>

    <div v-if="error" class="error-tip">
      <span>{{ error }}</span>
      <button type="button" aria-label="关闭错误提示" @click="error = ''">×</button>
    </div>

    <div class="workspace">
      <section class="panel input-panel">
        <div class="panel-head">
          <div>
            <span class="step">01</span>
            <h4>提交待审文本</h4>
          </div>
          <span class="state-badge" :class="{ live: streaming }">{{ statusLabel }}</span>
        </div>

        <p class="hint">
          应用内已配置审核范围、风险分级和固定输出格式。建议逐段提交，避免超长文本稀释命中位置。
        </p>

        <div class="sample-row">
          <button
            v-for="sample in samples"
            :key="sample.id"
            class="sample-chip"
            :class="{ active: activeSample === sample.id }"
            type="button"
            :title="sample.hint"
            @click="useSample(sample)"
          >
            {{ sample.label }}
          </button>
        </div>

        <textarea
          v-model="text"
          class="review-input"
          :maxlength="(meta?.maxChars ?? 20000) + 200"
          spellcheck="false"
          placeholder="粘贴需要审核的文案、评论、商品详情或客服话术…"
          @input="activeSample = ''"
        ></textarea>

        <div class="editor-foot">
          <span :class="{ danger: overLimit }">
            {{ charCount.toLocaleString() }} / {{ (meta?.maxChars ?? 20000).toLocaleString() }} 字符
          </span>
          <div class="actions">
            <button v-if="streaming" class="btn danger" type="button" @click="stopReview">停止</button>
            <button
              class="btn primary review-btn"
              type="button"
              :disabled="!ready || streaming || !text.trim() || overLimit"
              @click="startReview"
            >
              {{ streaming ? '正在审核…' : '开始合规审核' }}
            </button>
          </div>
        </div>

        <div class="risk-cloud" aria-label="审核维度">
          <span>政治安全</span><span>色情低俗</span><span>暴力恐怖</span><span>违禁交易</span>
          <span>辱骂攻击</span><span>广告营销</span><span>隐私数据</span><span>其他风险</span>
        </div>

        <div class="session-card">
          <div class="session-head">
            <strong>应用与会话</strong>
            <button class="text-btn" type="button" @click="newSession">新会话</button>
          </div>
          <dl>
            <div>
              <dt>APP ID</dt>
              <dd class="mono">
                {{ meta?.appId || '—' }}
                <button v-if="meta" class="copy-inline" type="button" @click="copyText('app', meta.appId)">
                  {{ copiedLabel === 'app' ? '已复制' : '复制' }}
                </button>
              </dd>
            </div>
            <div>
              <dt>SESSION</dt>
              <dd class="mono" :title="sessionId">{{ sessionShort }}</dd>
            </div>
            <div>
              <dt>端点</dt>
              <dd class="mono">{{ meta?.endpoint || '/bailian/agent/stream' }}</dd>
            </div>
          </dl>
        </div>

        <details class="prompt-box">
          <summary>
            <span>应用提示词副本</span>
            <small>只读 · 实际配置以百炼应用为准</small>
          </summary>
          <pre>{{ promptText || '正在读取提示词…' }}</pre>
        </details>
      </section>

      <section class="panel report-panel">
        <div class="panel-head">
          <div>
            <span class="step">02</span>
            <h4>审核报告</h4>
          </div>
          <div class="report-actions">
            <span v-if="output" class="stream-stat">{{ elapsedMs }} ms · {{ chunkCount }} 段</span>
            <button
              v-if="output"
              class="icon-btn"
              type="button"
              :disabled="streaming"
              @click="copyText('report', output)"
            >
              {{ copiedLabel === 'report' ? '已复制' : '复制报告' }}
            </button>
            <button v-if="output && !streaming" class="icon-btn" type="button" @click="resetReport">清空</button>
          </div>
        </div>

        <div v-if="!output && !streaming" class="report-empty">
          <div class="empty-mark">审</div>
          <strong>等待提交待审文本</strong>
          <p>应用会按固定结构输出审核结论、风险概览、逐条明细、修改建议和人工复核提示。</p>
          <ul>
            <li><b>拦截</b>：明确违规，禁止直接发布</li>
            <li><b>需修改</b>：存在中风险，修改后发布</li>
            <li><b>通过</b>：未发现已列明的风险</li>
          </ul>
        </div>

        <div v-else ref="reportBody" class="report-body" :class="{ streaming }">
          <div class="report-meta">
            <span class="live-dot" :class="{ on: streaming }"></span>
            <span>{{ streaming ? '正在接收应用输出…' : '本次审核完成' }}</span>
            <span class="report-chars">{{ receivedChars.toLocaleString() }} 字符</span>
          </div>
          <MarkdownText v-if="output" :content="output" />
          <div v-if="streaming && !output" class="thinking">
            <span></span><span></span><span></span>
            应用正在读取规则并定位风险片段
          </div>
          <span v-if="streaming && output" class="cursor">▍</span>
        </div>

        <div class="report-foot">
          <span>审核结果仅做风险识别与修改建议，不替代法律意见。</span>
          <span v-if="promptText">{{ promptText.length.toLocaleString() }} 字提示词</span>
        </div>
      </section>
    </div>
    </template>

    <DocumentAnalysisPanel v-show="activeTab === 'document'" />
    <KnowledgeBasePanel v-show="activeTab === 'knowledge'" />

    <section class="capability-grid">
      <article>
        <span>01</span>
        <strong>应用即服务</strong>
        <p>审核规则、模型和输出模板都在百炼应用中维护，代码只传 app-id 与文本。</p>
      </article>
      <article>
        <span>02</span>
        <strong>长文档分析</strong>
        <p><code>DashScopeDocumentAnalysisAdvisor</code> 上传文件，qwen-long 直接阅读全文。</p>
      </article>
      <article>
        <span>03</span>
        <strong>云端知识库</strong>
        <p><code>DashScopeCloudStore</code> 写入云端索引，Retriever 按问题召回片段。</p>
      </article>
    </section>
  </div>
</template>

<style scoped>
.compliance-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hero {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  padding: 24px;
  border-radius: 16px;
  background:
    radial-gradient(circle at 82% 12%, rgba(45, 212, 191, 0.22), transparent 38%),
    linear-gradient(120deg, #0f172a 0%, #1e3a8a 58%, #0f766e 100%);
  color: #e2e8f0;
}

.hero h3 {
  margin: 0;
  font-size: 23px;
  color: #fff;
}

.lead {
  max-width: 900px;
  margin: 10px 0 0;
  line-height: 1.7;
  color: #cbd5e1;
  font-size: 13px;
}

.lead code {
  color: #99f6e4;
}

.status-stack {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  min-width: 230px;
}

.status-pill {
  padding: 5px 11px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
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
  max-width: 300px;
  font-size: 11px;
  color: #94a3b8;
  text-align: right;
  overflow-wrap: anywhere;
}

.workspace-tabs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  padding: 5px;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  background: #fff;
}

.workspace-tab {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 2px 9px;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.workspace-tab > span {
  grid-row: 1 / 3;
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 7px;
  background: #f1f5f9;
  color: #94a3b8;
  font-size: 10px;
  font-weight: 800;
}

.workspace-tab strong {
  color: #334155;
  font-size: 12px;
}

.workspace-tab small {
  color: #94a3b8;
  font-size: 10px;
}

.workspace-tab:hover {
  background: #f8fafc;
}

.workspace-tab.active {
  border-color: #99f6e4;
  background: #f0fdfa;
}

.workspace-tab.active > span {
  background: #ccfbf1;
  color: #0f766e;
}

.workspace-tab.active strong {
  color: #0f766e;
}

.pipeline {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 11px 14px;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  background: #fff;
  color: #334155;
  font-size: 12px;
  font-weight: 600;
}

.pipeline i {
  color: #94a3b8;
  font-style: normal;
}

.pipeline span {
  padding: 3px 8px;
  border-radius: 6px;
  background: #f1f5f9;
}

.error-tip {
  display: flex;
  justify-content: space-between;
  gap: 12px;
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
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
}

.workspace {
  display: grid;
  grid-template-columns: minmax(340px, 0.86fr) minmax(460px, 1.14fr);
  gap: 16px;
  align-items: stretch;
}

.panel {
  min-width: 0;
  padding: 18px;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 4px 18px rgba(15, 23, 42, 0.04);
}

.input-panel,
.report-panel {
  display: flex;
  flex-direction: column;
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
  width: 27px;
  height: 27px;
  border-radius: 8px;
  background: #ccfbf1;
  color: #0f766e;
  font-size: 11px;
  font-weight: 800;
}

.hint {
  margin: 0 0 12px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.65;
}

.state-badge {
  padding: 4px 9px;
  border-radius: 999px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 11px;
  font-weight: 600;
}

.state-badge.live {
  background: #ccfbf1;
  color: #0f766e;
}

.sample-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
}

.sample-chip {
  padding: 5px 10px;
  border: 1px dashed #99f6e4;
  border-radius: 999px;
  background: #f0fdfa;
  color: #0f766e;
  font-size: 11px;
  cursor: pointer;
}

.sample-chip:hover,
.sample-chip.active {
  border-style: solid;
  border-color: #0d9488;
  background: #ccfbf1;
  font-weight: 600;
}

.review-input {
  width: 100%;
  min-height: 258px;
  resize: vertical;
  padding: 13px 14px;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  outline: none;
  background: #fbfdff;
  color: #1e293b;
  font: inherit;
  font-size: 13px;
  line-height: 1.75;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.review-input:focus {
  border-color: #0d9488;
  box-shadow: 0 0 0 3px rgba(13, 148, 136, 0.12);
}

.editor-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
  color: #94a3b8;
  font-size: 11px;
}

.editor-foot .danger {
  color: #dc2626;
  font-weight: 600;
}

.actions {
  display: flex;
  gap: 7px;
}

.btn {
  padding: 8px 14px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #fff;
  color: #334155;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.btn:hover:not(:disabled) {
  border-color: #94a3b8;
}

.btn.primary {
  border-color: #0f766e;
  background: #0f766e;
  color: #fff;
}

.btn.primary:hover:not(:disabled) {
  background: #115e59;
}

.btn.danger {
  border-color: #fca5a5;
  color: #b91c1c;
}

.btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.review-btn {
  min-width: 128px;
}

.risk-cloud {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin: 14px 0;
  padding-top: 12px;
  border-top: 1px dashed #e2e8f0;
}

.risk-cloud span {
  padding: 3px 7px;
  border-radius: 5px;
  background: #fff7ed;
  color: #9a3412;
  font-size: 10px;
}

.session-card {
  padding: 12px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #f8fafc;
}

.session-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 9px;
  color: #334155;
  font-size: 12px;
}

.text-btn {
  padding: 0;
  border: 0;
  background: transparent;
  color: #0f766e;
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
}

.session-card dl {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
}

.session-card dl > div {
  display: grid;
  grid-template-columns: 58px 1fr;
  gap: 8px;
  align-items: baseline;
}

.session-card dt {
  color: #94a3b8;
  font-size: 10px;
  letter-spacing: 0.06em;
}

.session-card dd {
  margin: 0;
  color: #334155;
  font-size: 11px;
  overflow-wrap: anywhere;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.copy-inline {
  margin-left: 6px;
  padding: 1px 5px;
  border: 1px solid #cbd5e1;
  border-radius: 4px;
  background: #fff;
  color: #64748b;
  font-size: 10px;
  cursor: pointer;
}

.prompt-box {
  margin-top: 12px;
  border-top: 1px dashed #e2e8f0;
  padding-top: 10px;
}

.prompt-box summary {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  color: #475569;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.prompt-box summary small {
  color: #94a3b8;
  font-size: 10px;
  font-weight: 400;
}

.prompt-box pre {
  max-height: 240px;
  margin: 10px 0 0;
  padding: 10px;
  overflow: auto;
  border-radius: 8px;
  background: #0f172a;
  color: #cbd5e1;
  font: 11px/1.65 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  white-space: pre-wrap;
}

.report-actions {
  display: flex;
  align-items: center;
  gap: 7px;
}

.stream-stat {
  color: #94a3b8;
  font-size: 10px;
}

.icon-btn {
  padding: 4px 8px;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  background: #fff;
  color: #475569;
  font-size: 10px;
  cursor: pointer;
}

.icon-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.report-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 430px;
  padding: 30px;
  border: 1px dashed #cbd5e1;
  border-radius: 12px;
  background: #fbfdff;
  text-align: center;
}

.empty-mark {
  display: grid;
  place-items: center;
  width: 48px;
  height: 48px;
  margin-bottom: 12px;
  border-radius: 14px;
  background: #ccfbf1;
  color: #0f766e;
  font-size: 21px;
  font-weight: 800;
}

.report-empty strong {
  color: #334155;
  font-size: 14px;
}

.report-empty p {
  max-width: 460px;
  margin: 8px 0 14px;
  color: #94a3b8;
  font-size: 12px;
  line-height: 1.7;
}

.report-empty ul {
  margin: 0;
  padding: 0;
  list-style: none;
  color: #64748b;
  font-size: 11px;
  line-height: 2;
}

.report-empty b {
  color: #0f766e;
}

.report-body {
  flex: 1;
  min-height: 430px;
  max-height: 660px;
  overflow: auto;
  padding: 14px 16px;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  background: #fcfdfe;
  color: #1e293b;
  font-size: 13px;
  line-height: 1.7;
}

.report-body.streaming {
  border-color: #99f6e4;
}

.report-meta {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 12px;
  padding-bottom: 8px;
  border-bottom: 1px dashed #e2e8f0;
  color: #64748b;
  font-size: 10px;
}

.report-chars {
  margin-left: auto;
}

.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #cbd5e1;
}

.live-dot.on {
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
  animation: pulse 1.2s infinite;
}

.thinking {
  display: flex;
  align-items: center;
  gap: 5px;
  color: #64748b;
  font-size: 12px;
}

.thinking span {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #14b8a6;
  animation: bounce 1.1s infinite;
}

.thinking span:nth-child(2) {
  animation-delay: 0.13s;
}

.thinking span:nth-child(3) {
  animation-delay: 0.26s;
}

.cursor {
  color: #0d9488;
  animation: blink 1s step-end infinite;
}

.report-foot {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 9px;
  color: #94a3b8;
  font-size: 10px;
}

.capability-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.capability-grid article {
  padding: 14px;
  border: 1px solid #e2e8f0;
  border-radius: 11px;
  background: #fff;
}

.capability-grid article > span {
  display: inline-block;
  margin-bottom: 7px;
  color: #0d9488;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.1em;
}

.capability-grid strong {
  display: block;
  margin-bottom: 5px;
  color: #1e293b;
  font-size: 12px;
}

.capability-grid p {
  margin: 0;
  color: #64748b;
  font-size: 11px;
  line-height: 1.6;
}

.capability-grid code {
  color: #0f766e;
  font-size: 10px;
}

@keyframes blink {
  50% { opacity: 0; }
}

@keyframes pulse {
  50% { box-shadow: 0 0 0 5px rgba(16, 185, 129, 0.08); }
}

@keyframes bounce {
  0%, 80%, 100% { transform: translateY(0); opacity: 0.45; }
  40% { transform: translateY(-4px); opacity: 1; }
}

@media (max-width: 1100px) {
  .workspace {
    grid-template-columns: 1fr;
  }

  .report-empty,
  .report-body {
    min-height: 340px;
  }
}

@media (max-width: 720px) {
  .hero {
    flex-direction: column;
  }

  .workspace-tabs {
    grid-template-columns: 1fr;
  }

  .status-stack {
    align-items: flex-start;
  }

  .status-line {
    text-align: left;
  }

  .capability-grid {
    grid-template-columns: 1fr;
  }

  .editor-foot,
  .report-foot {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
