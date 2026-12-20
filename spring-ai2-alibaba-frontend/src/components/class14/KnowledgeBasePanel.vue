<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { api } from '../../api/courses'
import { streamPostSse } from '../../api/request'
import MarkdownText from '../MarkdownText.vue'

interface ImportResult {
  /** 本次写入的文档片段数 */
  documents: number
  /** 百炼云端知识库索引名 */
  indexName: string
}

const sampleQuestions = [
  '这个知识库主要讲了什么？',
  '总结文档中的核心主题',
  '文档里有哪些适合面试复习的要点？',
  '如果资料不足，请明确说明'
]

const question = ref(sampleQuestions[0])
const answer = ref('')
const error = ref('')
const importing = ref(false)
const imported = ref<ImportResult | null>(null)
const streaming = ref(false)
const chunkCount = ref(0)
const elapsedMs = ref(0)
const copied = ref(false)
const controller = ref<AbortController | null>(null)

const canAsk = computed(() => !streaming.value && question.value.trim().length > 0)

function errorText(err: unknown): string {
  const e = err as { response?: { data?: { message?: string } | string }; message?: string }
  const data = e.response?.data
  return (typeof data === 'string' ? data : data?.message) || e.message || '请求失败'
}

async function importDocuments() {
  if (importing.value) return
  importing.value = true
  error.value = ''
  try {
    const { data } = await api.compliance.post<ImportResult>('/bailian/knowledge/import', null, {
      timeout: 300000
    })
    imported.value = data
  } catch (err) {
    error.value = errorText(err)
  } finally {
    importing.value = false
  }
}

async function ask() {
  if (!canAsk.value) return
  answer.value = ''
  error.value = ''
  chunkCount.value = 0
  elapsedMs.value = 0
  streaming.value = true
  controller.value = new AbortController()
  const startedAt = Date.now()

  try {
    await streamPostSse(
      `${api.compliance.defaults.baseURL}/bailian/knowledge/generate`,
      { message: question.value.trim() },
      {
        onEvent(event, data) {
          if (event === 'delta') {
            answer.value += data
            chunkCount.value += 1
          } else if (event === 'error') {
            error.value = data || '知识库问答失败'
          }
        }
      },
      controller.value.signal
    )
    elapsedMs.value = Date.now() - startedAt
  } catch (err) {
    if ((err as Error).name === 'AbortError') {
      error.value = '已停止本次问答'
    } else {
      error.value = errorText(err)
    }
  } finally {
    streaming.value = false
    controller.value = null
  }
}

function stop() {
  controller.value?.abort()
  controller.value = null
  streaming.value = false
}

async function copyAnswer() {
  try {
    await navigator.clipboard.writeText(answer.value)
    copied.value = true
    window.setTimeout(() => { copied.value = false }, 1500)
  } catch {
    error.value = '复制失败，请手动选择文本'
  }
}

onBeforeUnmount(stop)
</script>

<template>
  <div class="module-page">
    <div class="pipeline">
      <span>示例 PDF</span><i>→</i><span>CloudReader 解析</span><i>→</i>
      <span>DashScopeCloudStore</span><i>→</i><span>向量检索</span><i>→</i><span>流式回答</span>
    </div>

    <div v-if="error" class="error-tip">
      <span>{{ error }}</span>
      <button type="button" aria-label="关闭错误提示" @click="error = ''">×</button>
    </div>

    <div class="module-grid">
      <section class="panel setup-panel">
        <div class="panel-head">
          <div>
            <span class="step">01</span>
            <h4>准备云端知识库</h4>
          </div>
          <span class="index-tag">course14-knowledge</span>
        </div>
        <p class="hint">
          示例先把 PDF 解析成文档片段，再写入百炼云端向量库。索引在首次导入时创建，后续提问通过
          <code>DocumentRetrievalAdvisor</code> 自动召回相关片段。
        </p>

        <div class="import-card">
          <div class="file-line">
            <span class="pdf-mark">PDF</span>
            <div>
              <strong>spring_ai_alibaba_quickstart.pdf</strong>
              <small>课程内置示例文档 · 通过 DashScope 云端解析</small>
            </div>
          </div>
          <button class="primary-btn" type="button" :disabled="importing" @click="importDocuments">
            {{ importing ? '正在解析并写入云端…' : imported ? '重新导入文档' : '导入示例文档' }}
          </button>
          <p v-if="imported" class="import-ok">
            已写入 {{ imported.documents }} 个文档片段到 <code>{{ imported.indexName }}</code>
          </p>
        </div>

        <div class="flow-card">
          <span>1</span>
          <div><strong>CloudReader</strong><small>读取 PDF 并完成文档分段</small></div>
          <span>2</span>
          <div><strong>CloudStore</strong><small>写入百炼云端向量索引</small></div>
          <span>3</span>
          <div><strong>Retriever</strong><small>按问题召回相关片段</small></div>
        </div>

        <div class="question-area">
          <label for="knowledge-question">向知识库提问</label>
          <textarea
            id="knowledge-question"
            v-model="question"
            rows="4"
            placeholder="输入需要基于知识库回答的问题…"
          ></textarea>
          <div class="question-chips">
            <button
              v-for="item in sampleQuestions"
              :key="item"
              type="button"
              @click="question = item"
            >
              {{ item }}
            </button>
          </div>
        </div>

        <div class="actions">
          <button class="ask-btn" type="button" :disabled="!canAsk" @click="ask">
            {{ streaming ? '正在检索并回答…' : '基于知识库回答' }}
          </button>
          <button v-if="streaming" class="stop-btn" type="button" @click="stop">停止</button>
        </div>
      </section>

      <section class="panel answer-panel">
        <div class="panel-head">
          <div>
            <span class="step">02</span>
            <h4>知识库回答</h4>
          </div>
          <div class="head-actions">
            <span v-if="answer" class="meta-text">{{ elapsedMs }} ms · {{ chunkCount }} 段</span>
            <button v-if="answer && !streaming" class="ghost-btn" type="button" @click="copyAnswer">
              {{ copied ? '已复制' : '复制' }}
            </button>
          </div>
        </div>

        <div v-if="!answer && !streaming" class="empty-box">
          <div class="empty-mark">库</div>
          <strong>知识库还没有回答</strong>
          <p>先导入示例文档，再从左侧选择问题。回答会显示在这里，并保留流式生成过程。</p>
          <div class="note">
            <b>提示</b>
            <span>云端索引与账号绑定；切换百炼账号或工作空间后需要重新导入。</span>
          </div>
        </div>

        <div v-else class="answer-body">
          <div v-if="streaming" class="live-line">
            <span class="dot"></span>
            正在检索知识库并生成回答…
          </div>
          <MarkdownText v-if="answer" :content="answer" />
          <span v-if="streaming" class="cursor">▍</span>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.module-page { display: flex; flex-direction: column; gap: 16px; }
.pipeline {
  display: flex; align-items: center; flex-wrap: wrap; gap: 8px;
  padding: 11px 14px; border: 1px solid #e2e8f0; border-radius: 12px;
  background: #fff; color: #334155; font-size: 12px; font-weight: 600;
}
.pipeline i { color: #94a3b8; font-style: normal; }
.pipeline span { padding: 3px 8px; border-radius: 6px; background: #f1f5f9; }
.error-tip {
  display: flex; justify-content: space-between; gap: 12px; padding: 10px 14px;
  border: 1px solid #fecaca; border-radius: 9px; background: #fef2f2;
  color: #b91c1c; font-size: 12px;
}
.error-tip button { border: 0; background: transparent; color: #b91c1c; font-size: 18px; cursor: pointer; }
.module-grid { display: grid; grid-template-columns: minmax(340px, .88fr) minmax(430px, 1.12fr); gap: 16px; }
.panel {
  display: flex; flex-direction: column; min-width: 0; padding: 18px;
  border: 1px solid #e2e8f0; border-radius: 14px; background: #fff;
  box-shadow: 0 4px 18px rgba(15, 23, 42, .04);
}
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 10px; }
.panel-head > div { display: flex; align-items: center; gap: 9px; }
.panel h4 { margin: 0; font-size: 15px; color: #0f172a; }
.step {
  display: inline-flex; align-items: center; justify-content: center; width: 27px; height: 27px;
  border-radius: 8px; background: #dcfce7; color: #15803d; font-size: 11px; font-weight: 800;
}
.index-tag { padding: 4px 8px; border-radius: 999px; background: #f0fdf4; color: #15803d; font-size: 10px; font-weight: 700; }
.hint { margin: 0 0 12px; color: #64748b; font-size: 12px; line-height: 1.7; }
.import-card {
  padding: 13px; border: 1px solid #dcfce7; border-radius: 10px; background: #f8fffb;
}
.file-line { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; }
.pdf-mark {
  display: grid; place-items: center; width: 38px; height: 38px; border-radius: 9px;
  background: #dcfce7; color: #15803d; font-size: 10px; font-weight: 800;
}
.file-line strong { display: block; color: #334155; font-size: 11px; overflow-wrap: anywhere; }
.file-line small { color: #94a3b8; font-size: 10px; }
.primary-btn {
  width: 100%; padding: 8px 12px; border: 1px solid #16a34a; border-radius: 8px;
  background: #16a34a; color: #fff; font-size: 12px; font-weight: 700; cursor: pointer;
}
.primary-btn:hover:not(:disabled) { background: #15803d; }
.primary-btn:disabled { opacity: .55; cursor: wait; }
.import-ok { margin: 9px 0 0; color: #15803d; font-size: 10px; line-height: 1.5; }
.import-ok code { font-size: 10px; }
.flow-card {
  display: grid; grid-template-columns: 24px 1fr; gap: 8px 7px; margin-top: 14px;
  padding: 11px; border: 1px solid #e2e8f0; border-radius: 10px; background: #f8fafc;
}
.flow-card > span {
  display: grid; place-items: center; width: 20px; height: 20px; border-radius: 50%;
  background: #dcfce7; color: #15803d; font-size: 9px; font-weight: 800;
}
.flow-card strong { display: block; color: #475569; font-size: 11px; }
.flow-card small { color: #94a3b8; font-size: 10px; }
.question-area { display: flex; flex-direction: column; gap: 7px; margin-top: 14px; }
.question-area label { color: #475569; font-size: 11px; font-weight: 600; }
.question-area textarea {
  width: 100%; resize: vertical; padding: 9px 11px; border: 1px solid #cbd5e1;
  border-radius: 8px; outline: none; font: inherit; font-size: 12px; line-height: 1.6;
}
.question-area textarea:focus { border-color: #16a34a; box-shadow: 0 0 0 3px rgba(22, 163, 74, .1); }
.question-chips { display: flex; flex-wrap: wrap; gap: 5px; }
.question-chips button {
  padding: 4px 8px; border: 1px solid #e2e8f0; border-radius: 999px; background: #fff;
  color: #64748b; font-size: 10px; cursor: pointer;
}
.question-chips button:hover { border-color: #86efac; background: #f0fdf4; color: #15803d; }
.actions { display: flex; gap: 7px; margin-top: 14px; }
.ask-btn {
  flex: 1; padding: 9px 14px; border: 0; border-radius: 8px; background: #15803d;
  color: #fff; font-size: 12px; font-weight: 700; cursor: pointer;
}
.ask-btn:hover:not(:disabled) { background: #166534; }
.ask-btn:disabled { opacity: .5; cursor: not-allowed; }
.stop-btn {
  padding: 9px 12px; border: 1px solid #fca5a5; border-radius: 8px; background: #fff;
  color: #b91c1c; font-size: 11px; cursor: pointer;
}
.head-actions { display: flex; align-items: center; gap: 7px; }
.meta-text { color: #94a3b8; font-size: 10px; }
.ghost-btn {
  padding: 4px 8px; border: 1px solid #cbd5e1; border-radius: 6px; background: #fff;
  color: #475569; font-size: 10px; cursor: pointer;
}
.empty-box {
  flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 480px; padding: 30px; border: 1px dashed #cbd5e1; border-radius: 12px;
  background: #fbfdff; text-align: center;
}
.empty-mark {
  display: grid; place-items: center; width: 48px; height: 48px; border-radius: 14px;
  background: #dcfce7; color: #15803d; font-size: 20px; font-weight: 800;
}
.empty-box strong { margin-top: 12px; color: #334155; font-size: 14px; }
.empty-box p { max-width: 420px; margin: 8px 0 0; color: #94a3b8; font-size: 12px; line-height: 1.7; }
.note {
  display: flex; flex-direction: column; gap: 3px; margin-top: 16px; padding: 9px 12px;
  border-radius: 8px; background: #f0fdf4; color: #64748b; font-size: 10px; text-align: left;
}
.note b { color: #15803d; }
.answer-body {
  flex: 1; min-height: 480px; max-height: 680px; overflow: auto; padding: 14px 16px;
  border: 1px solid #e2e8f0; border-radius: 12px; background: #fcfdfe;
  font-size: 13px; line-height: 1.75;
}
.live-line { display: flex; align-items: center; gap: 7px; margin-bottom: 10px; color: #15803d; font-size: 10px; }
.dot {
  width: 7px; height: 7px; border-radius: 50%; background: #22c55e;
  animation: pulse 1.2s infinite;
}
.cursor { color: #16a34a; animation: blink 1s step-end infinite; }
@keyframes blink { 50% { opacity: 0; } }
@keyframes pulse { 50% { box-shadow: 0 0 0 5px rgba(34, 197, 94, .12); } }
@media (max-width: 1100px) {
  .module-grid { grid-template-columns: 1fr; }
  .empty-box, .answer-body { min-height: 340px; }
}
</style>
