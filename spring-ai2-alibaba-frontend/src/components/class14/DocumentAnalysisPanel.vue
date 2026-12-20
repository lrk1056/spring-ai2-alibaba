<script setup lang="ts">
import { computed, ref } from 'vue'
import { api } from '../../api/courses'
import MarkdownText from '../MarkdownText.vue'

const promptExamples = ['总结文本', '提炼 5 个要点', '解释文档里的核心概念', '生成一份学习提纲']

const mode = ref<'upload' | 'url'>('upload')
const file = ref<File | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const url = ref('')
const prompt = ref('总结文本')
const result = ref('')
const error = ref('')
const analyzing = ref(false)
const elapsedMs = ref(0)
const copied = ref(false)
const dragging = ref(false)

const fileSize = computed(() => {
  if (!file.value) return ''
  const kb = file.value.size / 1024
  return kb >= 1024 ? `${(kb / 1024).toFixed(1)} MB` : `${kb.toFixed(1)} KB`
})

function errorText(err: unknown): string {
  const e = err as { response?: { data?: { message?: string } | string }; message?: string }
  const data = e.response?.data
  return (typeof data === 'string' ? data : data?.message) || e.message || '文档分析失败'
}

function chooseFile() {
  fileInput.value?.click()
}

function setFile(selected: File | null) {
  if (selected) file.value = selected
}

function onFileChange(event: Event) {
  setFile((event.target as HTMLInputElement).files?.[0] || null)
}

function onDrop(event: DragEvent) {
  dragging.value = false
  setFile(event.dataTransfer?.files?.[0] || null)
}

function formatFileSize(bytes: number): string {
  const kb = bytes / 1024
  return kb >= 1024 ? `${(kb / 1024).toFixed(1)} MB` : `${kb.toFixed(1)} KB`
}

async function analyze() {
  if (analyzing.value) return
  if (mode.value === 'upload' && !file.value) {
    error.value = '请先选择要分析的文档'
    return
  }
  if (mode.value === 'url' && !url.value.trim()) {
    error.value = '请输入文档 URL'
    return
  }

  result.value = ''
  error.value = ''
  analyzing.value = true
  const startedAt = Date.now()

  try {
    if (mode.value === 'upload' && file.value) {
      const form = new FormData()
      form.append('file', file.value)
      form.append('prompt', prompt.value.trim() || '总结文本')
      const { data } = await api.compliance.post<string>('/bailian/document/analyze', form, {
        timeout: 300000
      })
      result.value = data
    } else {
      const { data } = await api.compliance.get<string>('/bailian/document/analyze-url', {
        params: { url: url.value.trim(), prompt: prompt.value.trim() || '总结文本' },
        timeout: 300000
      })
      result.value = data
    }
    elapsedMs.value = Date.now() - startedAt
  } catch (err) {
    error.value = errorText(err)
  } finally {
    analyzing.value = false
  }
}

async function copyResult() {
  try {
    await navigator.clipboard.writeText(result.value)
    copied.value = true
    window.setTimeout(() => { copied.value = false }, 1500)
  } catch {
    error.value = '复制失败，请手动选择文本'
  }
}
</script>

<template>
  <div class="module-page">
    <div class="pipeline">
      <span>上传 / URL</span><i>→</i><span>DocumentAnalysisAdvisor</span><i>→</i>
      <span>文件上传百炼</span><i>→</i><span>qwen-long</span><i>→</i><span>文本回答</span>
    </div>

    <div v-if="error" class="error-tip">
      <span>{{ error }}</span>
      <button type="button" aria-label="关闭错误提示" @click="error = ''">×</button>
    </div>

    <div class="module-grid">
      <section class="panel control-panel">
        <div class="panel-head">
          <div>
            <span class="step">01</span>
            <h4>选择长文档</h4>
          </div>
          <span class="model-tag">qwen-long</span>
        </div>
        <p class="hint">
          <code>DashScopeDocumentAnalysisAdvisor</code> 会先把文件上传到百炼临时存储，再让 qwen-long
          基于长上下文回答。适合 PDF、Word、TXT 等长文档。
        </p>

        <div class="mode-switch">
          <button type="button" :class="{ active: mode === 'upload' }" @click="mode = 'upload'">上传文件</button>
          <button type="button" :class="{ active: mode === 'url' }" @click="mode = 'url'">文档 URL</button>
        </div>

        <input
          ref="fileInput"
          type="file"
          class="file-input"
          accept=".pdf,.doc,.docx,.txt,.md,.csv,.xls,.xlsx"
          @change="onFileChange"
        />

        <div
          v-if="mode === 'upload'"
          class="drop-zone"
          :class="{ dragging, filled: file }"
          @click="chooseFile"
          @dragover.prevent="dragging = true"
          @dragleave.prevent="dragging = false"
          @drop.prevent="onDrop"
        >
          <div class="drop-icon">DOC</div>
          <template v-if="file">
            <strong>{{ file.name }}</strong>
            <span>{{ fileSize }} · 点击重新选择</span>
          </template>
          <template v-else>
            <strong>拖拽文档到这里，或点击选择</strong>
            <span>支持 PDF / Word / TXT，单文件上限 20 MB</span>
          </template>
        </div>

        <div v-else class="url-box">
          <label for="document-url">公开可访问的文档地址</label>
          <input
            id="document-url"
            v-model="url"
            type="url"
            placeholder="https://example.com/report.pdf"
            @keyup.enter="analyze"
          />
          <small>支持可直接下载的 PDF / DOCX / TXT；HTML 页面会自动提取静态正文，脚本渲染内容可能不完整。</small>
        </div>

        <div class="prompt-area">
          <label for="document-prompt">分析要求</label>
          <div class="prompt-chips">
            <button
              v-for="item in promptExamples"
              :key="item"
              type="button"
              :class="{ active: prompt === item }"
              @click="prompt = item"
            >
              {{ item }}
            </button>
          </div>
          <textarea id="document-prompt" v-model="prompt" rows="3"></textarea>
        </div>

        <div class="actions">
          <button class="primary-btn" type="button" :disabled="analyzing" @click="analyze">
            {{ analyzing ? 'qwen-long 正在阅读文档…' : '开始分析文档' }}
          </button>
          <span v-if="file" class="meta-text">{{ file.name }} · {{ formatFileSize(file.size) }}</span>
        </div>
      </section>

      <section class="panel result-panel">
        <div class="panel-head">
          <div>
            <span class="step">02</span>
            <h4>分析结果</h4>
          </div>
          <div class="head-actions">
            <span v-if="result" class="meta-text">{{ elapsedMs }} ms</span>
            <button v-if="result" class="ghost-btn" type="button" @click="copyResult">
              {{ copied ? '已复制' : '复制' }}
            </button>
          </div>
        </div>

        <div v-if="analyzing" class="loading-box">
          <span class="spinner"></span>
          <strong>文档已提交，正在生成分析结果</strong>
          <p>长文档可能需要几十秒，请保持页面打开。</p>
        </div>

        <div v-else-if="!result" class="empty-box">
          <div class="empty-mark">文</div>
          <strong>等待选择文档</strong>
          <p>上传 PDF 或输入公网 URL，然后选择“总结文本”或自定义分析要求。</p>
          <ul>
            <li>文档会上传到百炼临时存储</li>
            <li>模型使用 qwen-long 长上下文能力</li>
            <li>返回结果不写入本地磁盘</li>
          </ul>
        </div>

        <div v-else class="result-body">
          <MarkdownText :content="result" />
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
.module-grid { display: grid; grid-template-columns: minmax(330px, .84fr) minmax(430px, 1.16fr); gap: 16px; }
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
  border-radius: 8px; background: #dbeafe; color: #1d4ed8; font-size: 11px; font-weight: 800;
}
.model-tag { padding: 4px 9px; border-radius: 999px; background: #e0f2fe; color: #0369a1; font-size: 10px; font-weight: 700; }
.hint { margin: 0 0 12px; color: #64748b; font-size: 12px; line-height: 1.7; }
.mode-switch { display: flex; gap: 6px; padding: 3px; border-radius: 9px; background: #f1f5f9; margin-bottom: 12px; }
.mode-switch button {
  flex: 1; padding: 6px 10px; border: 0; border-radius: 7px; background: transparent;
  color: #64748b; font-size: 11px; font-weight: 600; cursor: pointer;
}
.mode-switch button.active { background: #fff; color: #1d4ed8; box-shadow: 0 1px 4px rgba(15, 23, 42, .08); }
.file-input { display: none; }
.drop-zone {
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px;
  min-height: 150px; padding: 18px; border: 1.5px dashed #bfdbfe; border-radius: 11px;
  background: #f8fbff; color: #64748b; text-align: center; cursor: pointer;
  transition: .15s ease;
}
.drop-zone:hover, .drop-zone.dragging { border-color: #2563eb; background: #eff6ff; }
.drop-zone.filled { border-style: solid; border-color: #93c5fd; }
.drop-zone strong { color: #334155; font-size: 12px; overflow-wrap: anywhere; }
.drop-zone span { font-size: 11px; color: #94a3b8; }
.drop-icon {
  display: grid; place-items: center; width: 38px; height: 38px; border-radius: 10px;
  background: #dbeafe; color: #1d4ed8; font-size: 11px; font-weight: 800;
}
.url-box { display: flex; flex-direction: column; gap: 6px; }
.url-box label, .prompt-area label { color: #475569; font-size: 11px; font-weight: 600; }
.url-box input {
  width: 100%; padding: 9px 11px; border: 1px solid #cbd5e1; border-radius: 8px;
  outline: none; font: inherit; font-size: 12px;
}
.url-box input:focus { border-color: #2563eb; box-shadow: 0 0 0 3px rgba(37, 99, 235, .1); }
.url-box small { color: #94a3b8; font-size: 10px; line-height: 1.5; }
.prompt-area { display: flex; flex-direction: column; gap: 7px; margin-top: 14px; }
.prompt-chips { display: flex; flex-wrap: wrap; gap: 5px; }
.prompt-chips button {
  padding: 4px 8px; border: 1px solid #e2e8f0; border-radius: 999px; background: #fff;
  color: #64748b; font-size: 10px; cursor: pointer;
}
.prompt-chips button.active { border-color: #93c5fd; background: #eff6ff; color: #1d4ed8; }
.prompt-area textarea {
  width: 100%; resize: vertical; padding: 9px 11px; border: 1px solid #cbd5e1;
  border-radius: 8px; outline: none; font: inherit; font-size: 12px; line-height: 1.6;
}
.prompt-area textarea:focus { border-color: #2563eb; box-shadow: 0 0 0 3px rgba(37, 99, 235, .1); }
.actions { display: flex; align-items: center; gap: 10px; margin-top: 14px; flex-wrap: wrap; }
.primary-btn {
  padding: 9px 16px; border: 0; border-radius: 8px; background: #1d4ed8;
  color: #fff; font-size: 12px; font-weight: 700; cursor: pointer;
}
.primary-btn:hover:not(:disabled) { background: #1e40af; }
.primary-btn:disabled { opacity: .55; cursor: wait; }
.meta-text { color: #94a3b8; font-size: 10px; }
.head-actions { display: flex; align-items: center; gap: 7px; }
.ghost-btn {
  padding: 4px 8px; border: 1px solid #cbd5e1; border-radius: 6px; background: #fff;
  color: #475569; font-size: 10px; cursor: pointer;
}
.loading-box, .empty-box {
  flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 450px; padding: 30px; border: 1px dashed #cbd5e1; border-radius: 12px;
  background: #fbfdff; text-align: center;
}
.loading-box strong, .empty-box strong { color: #334155; font-size: 14px; margin-top: 12px; }
.loading-box p, .empty-box p { max-width: 420px; margin: 8px 0 0; color: #94a3b8; font-size: 12px; line-height: 1.7; }
.empty-mark {
  display: grid; place-items: center; width: 48px; height: 48px; border-radius: 14px;
  background: #dbeafe; color: #1d4ed8; font-size: 20px; font-weight: 800;
}
.empty-box ul { margin: 16px 0 0; padding: 0; list-style: none; color: #64748b; font-size: 11px; line-height: 2; }
.spinner {
  width: 28px; height: 28px; border: 3px solid #dbeafe; border-top-color: #2563eb;
  border-radius: 50%; animation: spin .85s linear infinite;
}
.result-body {
  flex: 1; min-height: 450px; max-height: 660px; overflow: auto; padding: 14px 16px;
  border: 1px solid #e2e8f0; border-radius: 12px; background: #fcfdfe;
  font-size: 13px; line-height: 1.75;
}
@keyframes spin { to { transform: rotate(360deg); } }
@media (max-width: 1100px) {
  .module-grid { grid-template-columns: 1fr; }
  .loading-box, .empty-box, .result-body { min-height: 340px; }
}
</style>
