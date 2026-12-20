<script setup lang="ts">
import { reactive } from 'vue'
import { api } from '../api/courses'

/**
 * 课程16 · 质量评估
 *
 * 后端 5 个评估接口都基于同一个内置 RAG 流程（SimpleVectorStore + 内置"中国首都"文档）：
 * 先用 RetrievalAugmentationAdvisor 检索增强生成回答，再用不同评估器判断"回答是否站得住"。
 * 接口返回字符串：评估通过返回回答文本，不通过统一返回「暂无数据」，
 * 因此前端以 output === EMPTY 推断未通过（后端目前未返回结构化的 pass 字段）。
 */
const EMPTY = '暂无数据'

interface EvaluatorItem {
  key: string
  endpoint: string
  label: string
  family: 'Spring AI' | 'Spring AI Alibaba'
  desc: string
  loading: boolean
  ran: boolean
  pass: boolean | null
  output: string
  latencyMs: number
  error: string
}

const evaluators: EvaluatorItem[] = [
  {
    key: 'sa-relevancy',
    endpoint: '/ai/evaluation/sa/relevancy',
    label: 'RelevancyEvaluator',
    family: 'Spring AI',
    desc: '评估回答与用户问题 + 检索上下文是否相关，评估 RAG 流的整体质量',
    loading: false,
    ran: false,
    pass: null,
    output: '',
    latencyMs: 0,
    error: ''
  },
  {
    key: 'sa-fact-checking',
    endpoint: '/ai/evaluation/sa/fact-checking',
    label: 'FactCheckingEvaluator',
    family: 'Spring AI',
    desc: '验证回答（claim）是否被上下文（document）在逻辑上支持，用于检测幻觉',
    loading: false,
    ran: false,
    pass: null,
    output: '',
    latencyMs: 0,
    error: ''
  },
  {
    key: 'saa-answer-relevancy',
    endpoint: '/ai/evaluation/saa/answer-relevancy',
    label: 'AnswerRelevancyEvaluator',
    family: 'Spring AI Alibaba',
    desc: '评估回答与问题的相关性（RAG 三件套之一，由 dashscope starter 提供）',
    loading: false,
    ran: false,
    pass: null,
    output: '',
    latencyMs: 0,
    error: ''
  },
  {
    key: 'saa-answer-correctness',
    endpoint: '/ai/evaluation/saa/answer-correctness',
    label: 'AnswerCorrectnessEvaluator',
    family: 'Spring AI Alibaba',
    desc: '评估回答是否符合提供的上下文信息（事实正确性）',
    loading: false,
    ran: false,
    pass: null,
    output: '',
    latencyMs: 0,
    error: ''
  },
  {
    key: 'saa-answer-faithfulness',
    endpoint: '/ai/evaluation/saa/answer-faithfulness',
    label: 'AnswerFaithfulnessEvaluator',
    family: 'Spring AI Alibaba',
    desc: '评估回答对上下文事实的忠实度，也能发现凭空编造的内容',
    loading: false,
    ran: false,
    pass: null,
    output: '',
    latencyMs: 0,
    error: ''
  }
]

const items = reactive<EvaluatorItem[]>(evaluators.map(item => ({ ...item })))

/** 预设问题：命中语料 → 评估应通过；偏离语料 → 观察评估器如何拦截 */
const samples = [
  { label: '命中语料', query: '中国的首都是哪里?' },
  { label: '部分相关', query: '北京有什么好玩的地方?' },
  { label: '完全无关', query: '法国的首都是哪里?' }
]

const form = reactive({ query: samples[0].query })

function applySample(sample: { query: string }) {
  form.query = sample.query
  items.forEach(item => {
    item.ran = false
    item.pass = null
    item.output = ''
    item.error = ''
    item.latencyMs = 0
  })
}

async function runOne(item: EvaluatorItem) {
  if (!form.query.trim()) {
    item.error = '请先输入问题'
    return
  }
  item.loading = true
  item.error = ''
  item.ran = true
  const startedAt = performance.now()
  try {
    const { data } = await api.evaluation.get<string>(item.endpoint, { params: { query: form.query } })
    item.output = typeof data === 'string' ? data : JSON.stringify(data)
    item.latencyMs = Math.round(performance.now() - startedAt)
    item.pass = item.output !== EMPTY
  } catch (err) {
    item.error = messageOf(err)
  } finally {
    item.loading = false
  }
}

function runAll() {
  items.forEach(item => runOne(item))
}

function messageOf(err: unknown) {
  const exception = err as { response?: { data?: { message?: string } }; message?: string }
  return exception.response?.data?.message || exception.message || '请求失败'
}

function familyClass(family: string) {
  return family === 'Spring AI' ? 'family-sa' : 'family-saa'
}
</script>

<template>
  <div class="view evaluation-view">
    <p class="tip">
      质量评估 = 让<strong>另一个 LLM 当裁判</strong>。后端先用内置 RAG 流
      （SimpleVectorStore + RetrievalAugmentationAdvisor）生成回答，再用 5 个评估器
      判断“回答是否与上下文相符”。评估不通过时接口统一返回 <code>暂无数据</code>。
    </p>

    <div class="evaluation-layout">
      <section class="eval-card">
        <div class="card-title">
          <div>
            <span class="kicker">INPUT</span>
            <h3>评估问题</h3>
          </div>
        </div>

        <label class="field">
          <span>问题（query）</span>
          <textarea v-model="form.query" rows="3" placeholder="输入要评估的问题"></textarea>
        </label>

        <div class="preset-row">
          <button v-for="sample in samples" :key="sample.label" class="preset" @click="applySample(sample)">
            {{ sample.label }}
          </button>
        </div>

        <div class="btn-row">
          <button class="btn primary" :disabled="items.some(i => i.loading)" @click="runAll">
            {{ items.some(i => i.loading) ? '评估中…' : '运行全部 5 个评估器' }}
          </button>
        </div>

        <div class="meta-line">
          语料：内置“中国的首都”文档 · embedding <code>text-embedding-v3</code> · 模型 <code>qwen-plus</code>
        </div>

        <div class="notice">
          换一个问题会清空结果。选“完全无关”的问题（如法国首都）可以观察到评估器把回答拦下、
          接口返回「暂无数据」的效果。
        </div>
      </section>

      <section class="eval-results">
        <article
          v-for="item in items"
          :key="item.key"
          class="eval-card result-card"
          :class="{ pass: item.ran && !item.loading && item.pass, fail: item.ran && !item.loading && item.pass === false }"
        >
          <div class="card-title">
            <div>
              <span class="family-badge" :class="familyClass(item.family)">{{ item.family }}</span>
              <h3>{{ item.label }}</h3>
              <p class="desc">{{ item.desc }}</p>
            </div>
            <span v-if="item.ran && !item.loading && !item.error" class="status-badge" :class="item.pass ? 'ok' : 'no'">
              {{ item.pass ? '通过' : '未通过' }}
            </span>
          </div>

          <div class="btn-row">
            <button class="btn small" :disabled="item.loading" @click="runOne(item)">
              {{ item.loading ? '评估中…' : item.ran ? '重新评估' : '运行' }}
            </button>
            <span v-if="item.ran && !item.loading && !item.error" class="latency">{{ item.latencyMs }} ms</span>
          </div>

          <div v-if="item.loading" class="loading">
            <span class="spinner"></span>
            正在调用模型与评估器…
          </div>

          <div v-else-if="item.error" class="error-tip">
            <span>{{ item.error }}</span>
            <button type="button" @click="item.error = ''">×</button>
          </div>

          <template v-else-if="item.ran">
            <div class="output">{{ item.output }}</div>
            <details class="raw">
              <summary>接口信息</summary>
              <pre>GET {{ item.endpoint }}?query={{ encodeURIComponent(form.query) }}</pre>
            </details>
          </template>

          <div v-else class="empty">尚未运行</div>
        </article>
      </section>
    </div>
  </div>
</template>

<style scoped>
.evaluation-view code { background: #eef2ff; color: #3730a3; padding: 1px 5px; border-radius: 4px; }
.evaluation-layout { display: grid; grid-template-columns: minmax(300px, 0.8fr) minmax(480px, 1.2fr); gap: 16px; align-items: start; }
.eval-card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px; }
.card-title { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.card-title h3 { margin: 4px 0 0; font-size: 16px; }
.kicker { color: #9ca3af; font-size: 10px; font-weight: 700; letter-spacing: .12em; }
.desc { color: #6b7280; font-size: 12px; line-height: 1.6; margin: 6px 0 0; }
.family-badge { border-radius: 4px; padding: 2px 8px; font-size: 11px; font-weight: 600; }
.family-sa { color: #1d4ed8; background: #eff6ff; border: 1px solid #bfdbfe; }
.family-saa { color: #047857; background: #ecfdf5; border: 1px solid #a7f3d0; }
.status-badge { border-radius: 999px; padding: 4px 10px; font-size: 12px; font-weight: 600; white-space: nowrap; }
.status-badge.ok { color: #047857; background: #ecfdf5; border: 1px solid #a7f3d0; }
.status-badge.no { color: #b91c1c; background: #fef2f2; border: 1px solid #fecaca; }
.field { display: flex; flex-direction: column; gap: 6px; margin-bottom: 14px; font-size: 12px; color: #4b5563; }
.field textarea { width: 100%; border: 1px solid #d1d5db; border-radius: 6px; padding: 9px 10px; font: inherit; font-size: 13px; color: #111827; resize: vertical; }
.field textarea:focus { outline: 2px solid #bfdbfe; border-color: #2563eb; }
.preset-row { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 14px; }
.preset { border: 1px dashed #93c5fd; background: #eff6ff; color: #1d4ed8; padding: 4px 10px; border-radius: 12px; cursor: pointer; font-size: 12px; }
.btn-row { display: flex; align-items: center; gap: 10px; }
.btn { border: 1px solid #d1d5db; background: #fff; color: #374151; border-radius: 6px; padding: 9px 14px; cursor: pointer; font: inherit; font-size: 13px; }
.btn.primary { background: #2563eb; border-color: #2563eb; color: #fff; font-weight: 600; }
.btn.primary:disabled { opacity: .6; cursor: not-allowed; }
.btn.small { padding: 5px 12px; font-size: 12px; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
.meta-line { color: #6b7280; font-size: 12px; margin-top: 12px; }
.notice { margin-top: 14px; padding: 10px 12px; background: #fffbeb; border: 1px solid #fde68a; border-radius: 6px; color: #92400e; font-size: 12px; line-height: 1.6; }
.eval-results { display: grid; grid-template-columns: 1fr; gap: 12px; }
.result-card.pass { border-color: #a7f3d0; background: #f0fdf4; }
.result-card.fail { border-color: #fecaca; background: #fef7f7; }
.result-card .btn.small { border-color: #d1d5db; }
.latency { color: #6b7280; font-size: 12px; background: #f3f4f6; border-radius: 999px; padding: 3px 10px; }
.loading { display: flex; align-items: center; gap: 8px; color: #6b7280; font-size: 13px; padding: 6px 0; }
.spinner { width: 14px; height: 14px; border: 2px solid #bfdbfe; border-top-color: #2563eb; border-radius: 50%; animation: spin .8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
.output { background: #f9fafb; border: 1px solid #e5e7eb; border-radius: 6px; padding: 10px 12px; font-size: 13px; line-height: 1.7; color: #111827; white-space: pre-wrap; }
.empty { color: #9ca3af; font-size: 13px; padding: 6px 0; }
.error-tip { display: flex; justify-content: space-between; align-items: center; gap: 8px; background: #fef2f2; border: 1px solid #fecaca; color: #b91c1c; border-radius: 6px; padding: 8px 10px; font-size: 12px; }
.error-tip button { border: 0; background: none; color: inherit; cursor: pointer; font-size: 14px; }
.raw { margin-top: 10px; font-size: 12px; }
.raw summary { color: #2563eb; cursor: pointer; }
.raw pre { background: #0f172a; color: #a5f3fc; padding: 12px; border-radius: 6px; overflow: auto; max-height: 200px; font-size: 11px; line-height: 1.5; }
@media (max-width: 1000px) {
  .evaluation-layout { grid-template-columns: 1fr; }
}
</style>
