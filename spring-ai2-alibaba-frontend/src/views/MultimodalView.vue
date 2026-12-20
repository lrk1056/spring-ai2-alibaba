<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/courses'

type WorkspaceTab = 'image' | 'tts' | 'asr'

const workspaces: Array<{ id: WorkspaceTab; label: string; desc: string }> = [
  { id: 'image', label: '文生图', desc: 'DashScopeImageModel 提交百炼图像任务并轮询，默认模型在 yaml 中配置' },
  { id: 'tts', label: '语音合成', desc: 'TextToSpeechModel 同步调用返回音频 URL，流式接口可边合成边播放' },
  { id: 'asr', label: '语音识别', desc: 'qwen3-asr-flash 直接识别音频 URL，返回结构化文本结果' }
]

interface MultimodalMeta {
  /** 后端是否已就绪 */
  ready: boolean
  /** 密钥是否缺失 */
  keyMissing: boolean
  /** 图像生成模型 */
  imageModel: string
  /** 语音合成模型 */
  ttsModel: string
  /** 语音识别模型 */
  asrModel: string
  /** 可选音色列表 */
  voices: string[]
}

interface ImageResult {
  /** 使用的模型 */
  model: string
  /** 图片 URL 列表 */
  images: string[]
  /** 本次生成耗时（毫秒） */
  latencyMs: number
}

interface TtsResult {
  /** 使用的模型 */
  model: string
  /** 合成音频 URL */
  audioUrl: string
  /** 音色 */
  voice: string
  /** 本次合成耗时（毫秒） */
  latencyMs: number
}

interface TranscriptionResult {
  /** 使用的模型 */
  model: string
  /** 识别出的文本 */
  text: string
  /** 本次识别耗时（毫秒） */
  latencyMs: number
}

const meta = ref<MultimodalMeta | null>(null)
const activeTab = ref<WorkspaceTab>('image')
const loadError = ref('')

// —— 文生图 ——
const imagePrompt = ref('一只戴墨镜的橘猫在沙滩上冲浪，扁平插画风格，色彩明快')
const imageSize = ref('1024x1024')
const generating = ref(false)
const imageResult = ref<ImageResult | null>(null)
const imageError = ref('')

// —— 语音合成 ——
const ttsText = ref('你好，欢迎学习 Spring AI Alibaba 课程 15：多模态示例。这一课我们把图像与语音放进同一个工程。')
const ttsVoice = ref('Cherry')
const ttsRate = ref(1)
const synthesizing = ref(false)
const ttsResult = ref<TtsResult | null>(null)
const ttsError = ref('')

// —— 语音识别 ——
const asrUrl = ref('https://dashscope.oss-cn-beijing.aliyuncs.com/audios/welcome.mp3')
const transcribing = ref(false)
const asrResult = ref<TranscriptionResult | null>(null)
const asrError = ref('')

const ready = computed(() => meta.value?.ready ?? false)

const pipelines: Record<WorkspaceTab, string[]> = {
  image: ['画面描述', 'ImageModel', '提交百炼任务', '轮询生成结果', '返回图片 URL'],
  tts: ['朗读文本', 'TextToSpeechModel', 'qwen3-tts-flash', '同步合成', '返回音频 URL'],
  asr: ['音频 URL', 'TranscriptionModel', 'qwen3-asr-flash', '云端识别', '返回文本']
}

function errorText(err: unknown): string {
  const e = err as { response?: { data?: { message?: string } }; message?: string }
  return e.response?.data?.message || e.message || '请求失败'
}

async function loadMeta() {
  try {
    const { data } = await api.multimodal.get<MultimodalMeta>('/multimodal/meta')
    meta.value = data
    if (data.voices?.length && !data.voices.includes(ttsVoice.value)) {
      ttsVoice.value = data.voices[0]
    }
  } catch (err) {
    loadError.value = `无法读取课程 15 状态：${errorText(err)}`
  }
}

async function generateImage() {
  generating.value = true
  imageError.value = ''
  imageResult.value = null
  try {
    const [width, height] = imageSize.value.split('x').map(v => Number(v))
    const { data } = await api.multimodal.post<ImageResult>('/multimodal/image', {
      prompt: imagePrompt.value,
      width,
      height
    })
    imageResult.value = data
  } catch (err) {
    imageError.value = errorText(err)
  } finally {
    generating.value = false
  }
}

async function synthesize() {
  synthesizing.value = true
  ttsError.value = ''
  ttsResult.value = null
  try {
    const { data } = await api.multimodal.post<TtsResult>('/multimodal/tts', {
      text: ttsText.value,
      voice: ttsVoice.value,
      rate: ttsRate.value
    })
    ttsResult.value = data
  } catch (err) {
    ttsError.value = errorText(err)
  } finally {
    synthesizing.value = false
  }
}

async function transcribe() {
  transcribing.value = true
  asrError.value = ''
  asrResult.value = null
  try {
    const { data } = await api.multimodal.post<TranscriptionResult>('/multimodal/transcription', {
      audioUrl: asrUrl.value
    })
    asrResult.value = data
  } catch (err) {
    asrError.value = errorText(err)
  } finally {
    transcribing.value = false
  }
}

onMounted(loadMeta)
</script>

<template>
  <div class="multimodal-page">
    <section class="hero">
      <div class="hero-copy">
        <h3>文生图 · 语音合成 · 语音识别</h3>
        <p class="lead">
          融合官方 dashscope-image 与 dashscope-audio 示例：同一个 DashScope Key 驱动图像生成、语音合成与语音识别三种多模态能力。
        </p>
      </div>
      <div class="status-stack">
        <span class="status-pill" :class="ready ? 'ok' : 'warn'">
          {{ ready ? '密钥已配置' : (meta?.keyMissing ? '缺少 API Key' : '正在读取状态') }}
        </span>
        <span v-if="meta" class="status-line mono">{{ meta.imageModel }}</span>
        <span v-if="meta" class="status-line mono">{{ meta.ttsModel }} · {{ meta.asrModel }}</span>
      </div>
    </section>

    <nav class="workspace-tabs" aria-label="课程15 工作区">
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

    <div class="pipeline" aria-label="当前能力调用流程">
      <template v-for="(step, i) in pipelines[activeTab]" :key="step">
        <span>{{ step }}</span>
        <i v-if="i < pipelines[activeTab].length - 1">→</i>
      </template>
    </div>

    <div v-if="loadError" class="error-tip">
      <span>{{ loadError }}</span>
      <button type="button" aria-label="关闭错误提示" @click="loadError = ''">×</button>
    </div>

    <!-- 文生图 -->
    <div v-show="activeTab === 'image'" class="workspace">
      <section class="panel input-panel">
        <div class="panel-head">
          <div>
            <span class="step">01</span>
            <h4>描述画面</h4>
          </div>
          <span class="state-badge" :class="{ live: generating }">{{ generating ? '生成中' : (imageResult ? '已生成' : '待生成') }}</span>
        </div>

        <p class="hint">
          图像生成为异步任务，<code>DashScopeImageModel</code> 内部完成提交与轮询。首次生成通常需要 10~30 秒。
        </p>

        <textarea
          v-model="imagePrompt"
          class="main-input tall-input"
          rows="4"
          spellcheck="false"
          placeholder="描述想生成的画面，越具体效果越好…"
        ></textarea>

        <div class="option-row">
          <label>
            尺寸
            <select v-model="imageSize">
              <option value="1024x1024">1024 × 1024（方形）</option>
              <option value="1280x720">1280 × 720（横版）</option>
              <option value="720x1280">720 × 1280（竖版）</option>
            </select>
          </label>
          <button
            class="btn primary"
            type="button"
            :disabled="!ready || generating || !imagePrompt.trim()"
            @click="generateImage"
          >
            {{ generating ? '正在生成…' : '生成图片' }}
          </button>
        </div>

        <div v-if="imageError" class="error-tip">
          <span>{{ imageError }}</span>
          <button type="button" aria-label="关闭错误提示" @click="imageError = ''">×</button>
        </div>
      </section>

      <section class="panel output-panel image-output">
        <div class="panel-head">
          <div>
            <span class="step">02</span>
            <h4>生成结果</h4>
          </div>
          <span v-if="imageResult" class="stream-stat">{{ imageResult.latencyMs }} ms · {{ imageResult.model }}</span>
        </div>

        <div v-if="!imageResult && !generating" class="empty">
          <div class="empty-mark">图</div>
          <strong>等待生成</strong>
          <p>图片 URL 由百炼返回，有效期有限，如需长期使用请及时下载保存。</p>
        </div>

        <div v-else-if="generating" class="thinking">
          <span></span><span></span><span></span>
          正在提交百炼图像任务并轮询结果…
        </div>

        <div v-else class="image-grid">
          <a
            v-for="url in imageResult!.images"
            :key="url"
            :href="url"
            target="_blank"
            rel="noopener"
          >
            <img :src="url" alt="生成结果" loading="lazy" />
          </a>
        </div>
      </section>
    </div>

    <!-- 语音合成 -->
    <div v-show="activeTab === 'tts'" class="workspace">
      <section class="panel input-panel">
        <div class="panel-head">
          <div>
            <span class="step">01</span>
            <h4>朗读文本</h4>
          </div>
          <span class="state-badge" :class="{ live: synthesizing }">{{ synthesizing ? '合成中' : (ttsResult ? '已合成' : '待合成') }}</span>
        </div>

        <p class="hint">
          <code>qwen3-tts-flash</code> 同步调用直接返回音频 URL；<code>TextToSpeechModel</code> 的流式接口适合边合成边播放的场景。
        </p>

        <textarea
          v-model="ttsText"
          class="main-input"
          rows="4"
          spellcheck="false"
          placeholder="输入需要朗读的文本…"
        ></textarea>

        <div class="option-row">
          <label>
            音色
            <select v-model="ttsVoice">
              <option v-for="voice in meta?.voices ?? ['Cherry']" :key="voice" :value="voice">{{ voice }}</option>
            </select>
          </label>
          <label class="rate">
            语速 {{ ttsRate.toFixed(1) }}x
            <input v-model.number="ttsRate" type="range" min="0.5" max="2" step="0.1" />
          </label>
          <button
            class="btn primary"
            type="button"
            :disabled="!ready || synthesizing || !ttsText.trim()"
            @click="synthesize"
          >
            {{ synthesizing ? '正在合成…' : '合成语音' }}
          </button>
        </div>

        <div v-if="ttsError" class="error-tip">
          <span>{{ ttsError }}</span>
          <button type="button" aria-label="关闭错误提示" @click="ttsError = ''">×</button>
        </div>
      </section>

      <section class="panel output-panel">
        <div class="panel-head">
          <div>
            <span class="step">02</span>
            <h4>试听</h4>
          </div>
          <span v-if="ttsResult" class="stream-stat">{{ ttsResult.latencyMs }} ms · {{ ttsResult.voice }}</span>
        </div>

        <div v-if="!ttsResult && !synthesizing" class="empty">
          <div class="empty-mark">声</div>
          <strong>等待合成</strong>
          <p>合成结果为音频 URL，可直接在浏览器播放或下载。</p>
        </div>

        <div v-else-if="synthesizing" class="thinking">
          <span></span><span></span><span></span>
          正在调用 qwen3-tts-flash 合成语音…
        </div>

        <div v-else class="audio-box">
          <audio :src="ttsResult!.audioUrl" controls preload="metadata"></audio>
          <a :href="ttsResult!.audioUrl" target="_blank" rel="noopener" class="text-btn">下载音频</a>
        </div>
      </section>
    </div>

    <!-- 语音识别 -->
    <div v-show="activeTab === 'asr'" class="workspace">
      <section class="panel input-panel">
        <div class="panel-head">
          <div>
            <span class="step">01</span>
            <h4>音频地址</h4>
          </div>
          <span class="state-badge" :class="{ live: transcribing }">{{ transcribing ? '识别中' : (asrResult ? '已识别' : '待识别') }}</span>
        </div>

        <p class="hint">
          <code>qwen3-asr-flash</code> 接收可公网访问的音频文件（wav / mp3 等），返回识别文本；本地上传可扩展为文件转存后再识别。
        </p>

        <input
          v-model="asrUrl"
          class="main-input url-input"
          type="text"
          spellcheck="false"
          placeholder="https://example.com/sample.mp3"
        />

        <div class="option-row">
          <span class="hint-inline">示例音频由 DashScope 官方提供</span>
          <button
            class="btn primary"
            type="button"
            :disabled="!ready || transcribing || !asrUrl.trim()"
            @click="transcribe"
          >
            {{ transcribing ? '正在识别…' : '开始识别' }}
          </button>
        </div>

        <div v-if="asrError" class="error-tip">
          <span>{{ asrError }}</span>
          <button type="button" aria-label="关闭错误提示" @click="asrError = ''">×</button>
        </div>
      </section>

      <section class="panel output-panel">
        <div class="panel-head">
          <div>
            <span class="step">02</span>
            <h4>识别文本</h4>
          </div>
          <span v-if="asrResult" class="stream-stat">{{ asrResult.latencyMs }} ms · {{ asrResult.model }}</span>
        </div>

        <div v-if="!asrResult && !transcribing" class="empty">
          <div class="empty-mark">文</div>
          <strong>等待识别</strong>
          <p>识别结果为纯文本，可直接用于字幕、纪要与后续处理。</p>
        </div>

        <div v-else-if="transcribing" class="thinking">
          <span></span><span></span><span></span>
          正在调用 qwen3-asr-flash 识别音频…
        </div>

        <p v-else class="asr-text">{{ asrResult!.text || '（未识别到内容）' }}</p>
      </section>
    </div>

  </div>
</template>

<style scoped>
.multimodal-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 24px;
  padding: 20px 24px;
  border-radius: 16px;
  background: linear-gradient(120deg, #16213e, #0f3460);
  color: #f5f7fb;
}

.hero h3 {
  margin: 0 0 8px;
  font-size: 20px;
}

.lead {
  margin: 0;
  font-size: 13px;
  color: rgba(245, 247, 251, 0.78);
}

.status-stack {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.status-pill {
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
}

.status-pill.ok {
  background: rgba(52, 199, 89, 0.18);
  color: #7ee2a0;
}

.status-pill.warn {
  background: rgba(255, 159, 10, 0.18);
  color: #ffcf7d;
}

.status-line {
  font-size: 12px;
  color: rgba(245, 247, 251, 0.6);
}

.mono {
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
}

.workspace-tabs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.workspace-tab {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 14px 16px;
  border: 1px solid #e5e8f0;
  border-radius: 14px;
  background: #fff;
  cursor: pointer;
  text-align: left;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.workspace-tab span {
  font-size: 11px;
  color: #8a93a6;
  font-weight: 700;
}

.workspace-tab strong {
  font-size: 15px;
  color: #1c2333;
}

.workspace-tab small {
  font-size: 12px;
  color: #8a93a6;
  line-height: 1.5;
}

.workspace-tab.active {
  border-color: #0f3460;
  box-shadow: 0 0 0 2px rgba(15, 52, 96, 0.12);
  background: #f2f7ff;
}

.pipeline {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  border-radius: 12px;
  background: #f4f6fb;
  font-size: 12px;
  color: #47506b;
}

.pipeline span {
  padding: 3px 10px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid #e2e7f2;
}

.pipeline i {
  color: #9aa3b8;
  font-style: normal;
}

.workspace {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
}

.panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px;
  border: 1px solid #e5e8f0;
  border-radius: 16px;
  background: #fff;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.panel-head > div:first-child {
  display: flex;
  align-items: center;
  gap: 10px;
}

.step {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: #0f3460;
  color: #fff;
  font-size: 12px;
  font-weight: 700;
}

.panel-head h4 {
  margin: 0;
  font-size: 15px;
  color: #1c2333;
}

.state-badge {
  padding: 3px 10px;
  border-radius: 999px;
  background: #f0f2f8;
  color: #6b7490;
  font-size: 12px;
}

.state-badge.live {
  background: rgba(15, 52, 96, 0.1);
  color: #0f3460;
}

.hint {
  margin: 0;
  font-size: 12.5px;
  color: #7a8299;
  line-height: 1.6;
}

.main-input {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid #dde2ee;
  border-radius: 10px;
  font-size: 13px;
  font-family: inherit;
  color: #1c2333;
  resize: vertical;
  box-sizing: border-box;
}

.main-input:focus {
  outline: none;
  border-color: #0f3460;
}

.url-input {
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
}

.option-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
}

.option-row label {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  color: #47506b;
}

.option-row select {
  padding: 6px 10px;
  border: 1px solid #dde2ee;
  border-radius: 8px;
  font-size: 13px;
  background: #fff;
}

.option-row input[type='range'] {
  width: 110px;
}

.hint-inline {
  font-size: 12px;
  color: #9aa3b8;
  margin-right: auto;
}

.actions-right {
  margin-left: auto;
}

.btn {
  padding: 9px 18px;
  border: none;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 0.2s;
}

.btn.primary {
  background: #0f3460;
  color: #fff;
}

.btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.error-tip {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border-radius: 10px;
  background: rgba(255, 69, 58, 0.08);
  border: 1px solid rgba(255, 69, 58, 0.25);
  color: #c0392b;
  font-size: 12.5px;
}

.error-tip button {
  border: none;
  background: none;
  color: inherit;
  font-size: 16px;
  cursor: pointer;
}

.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 36px 20px;
  text-align: center;
  color: #7a8299;
}

.empty-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  border-radius: 16px;
  background: #f0f3fa;
  color: #0f3460;
  font-size: 22px;
  font-weight: 700;
}

.empty strong {
  color: #1c2333;
  font-size: 14px;
}

.empty p {
  margin: 0;
  font-size: 12.5px;
  max-width: 320px;
  line-height: 1.6;
}

.tall-input {
  min-height: 300px;
}

.image-output {
  min-height: 480px;
}

.image-output .empty {
  flex: 1;
  justify-content: center;
}

.thinking {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 24px;
  color: #7a8299;
  font-size: 13px;
}

.thinking span {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #0f3460;
  animation: blink 1.2s infinite ease-in-out;
}

.thinking span:nth-child(2) {
  animation-delay: 0.2s;
}

.thinking span:nth-child(3) {
  animation-delay: 0.4s;
}

@keyframes blink {
  0%, 80%, 100% { opacity: 0.25; }
  40% { opacity: 1; }
}

.image-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 12px;
}

.image-grid img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: 12px;
  border: 1px solid #e5e8f0;
  display: block;
}

/* 生成结果面板内：图片撑满面板高度，保持比例居中 */
.image-output .image-grid {
  flex: 1;
  min-height: 0;
  display: flex;
  justify-content: center;
}

.image-output .image-grid a {
  display: block;
  height: 100%;
}

.image-output .image-grid img {
  width: auto;
  aspect-ratio: auto;
  height: 100%;
  max-width: 100%;
  object-fit: contain;
}

.audio-box {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  border-radius: 12px;
  background: #f4f6fb;
}

.audio-box audio {
  width: 100%;
}

.text-btn {
  border: none;
  background: none;
  color: #0f3460;
  font-size: 12.5px;
  cursor: pointer;
  text-decoration: underline;
}

.asr-text {
  margin: 0;
  padding: 16px;
  border-radius: 12px;
  background: #f4f6fb;
  font-size: 14px;
  line-height: 1.8;
  color: #1c2333;
  white-space: pre-wrap;
}

.stream-stat {
  font-size: 12px;
  color: #8a93a6;
}

@media (max-width: 960px) {
  .hero {
    flex-direction: column;
    align-items: flex-start;
  }

  .status-stack {
    align-items: flex-start;
  }

  .workspace {
    grid-template-columns: 1fr;
  }

  .workspace-tabs {
    grid-template-columns: 1fr;
  }
}
</style>
