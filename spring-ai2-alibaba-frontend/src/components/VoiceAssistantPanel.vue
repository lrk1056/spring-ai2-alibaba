<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import EndpointTag from './EndpointTag.vue'

/**
 * 语音助手面板（课程31 共用：框架事件流版 / DashScope SDK 版）：
 * - WebSocket：文本帧发送用户文本，二进制帧发送 PCM 16k 单声道音频；
 * - 服务端推送 JSON 事件：stt_chunk / stt_output / agent_chunk / agent_end / tts_chunk / error；
 * - tts_chunk 的 audio 为 base64 PCM 16k，使用 Web Audio API 顺序播放。
 */
const props = defineProps<{
  base: string
  mode: 'framework' | 'sdk'
  wsPath: string
  port?: string
  intro: string
}>()

const status = ref<Record<string, any> | null>(null)
const wsState = ref('未连接')
const logs = ref<string[]>([])
const input = ref('')
const recording = ref(false)
const apiKeyConfigured = ref(true)

let ws: WebSocket | null = null
let audioCtx: AudioContext | null = null
let nextPlayTime = 0
let mediaStream: MediaStream | null = null
let processor: ScriptProcessorNode | null = null
let sourceNode: MediaStreamAudioSourceNode | null = null
let pcmChunks: Int16Array[] = []

const chatPath = `/voice/${props.mode}/chat`
const ttsPath = `/voice/${props.mode}/tts`

/** 与后端 query_booking / change_flight_date 工具匹配的示例问题 */
const presets = [
  '查一下预订 0001 的详情',
  '查一下预订 0002 的航班信息',
  '把预订 0001 的日期改到 2026-03-01',
  '把预订 0002 的日期改到 2026-04-10'
]

function usePreset(text: string) {
  input.value = text
  if (wsState.value === '已连接') {
    sendText()
  } else {
    log('已填入示例文本，连接 WebSocket 后再点击「发送文本」')
  }
}

function log(text: string) {
  const now = new Date().toLocaleTimeString()
  logs.value.push(`[${now}] ${text}`)
  if (logs.value.length > 200) logs.value.splice(0, logs.value.length - 200)
}

function ensureAudioCtx() {
  if (!audioCtx) audioCtx = new AudioContext()
  if (audioCtx.state === 'suspended') audioCtx.resume()
  return audioCtx
}

function playPcmBase64(base64: string) {
  try {
    const ctx = ensureAudioCtx()
    const bin = atob(base64)
    const bytes = new Uint8Array(bin.length)
    for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i)
    const pcm = new Int16Array(bytes.buffer, 0, Math.floor(bytes.length / 2))
    if (!pcm.length) return
    const float = new Float32Array(pcm.length)
    for (let i = 0; i < pcm.length; i++) float[i] = pcm[i] / 32768
    const buffer = ctx.createBuffer(1, float.length, 16000)
    buffer.copyToChannel(float, 0)
    const src = ctx.createBufferSource()
    src.buffer = buffer
    src.connect(ctx.destination)
    const startAt = Math.max(ctx.currentTime + 0.02, nextPlayTime)
    src.start(startAt)
    nextPlayTime = startAt + buffer.duration
  } catch (e) {
    log('播放音频失败：' + (e as Error).message)
  }
}

function connect() {
  const protocol = location.protocol === 'https:' ? 'wss' : 'ws'
  ws = new WebSocket(`${protocol}://${location.host}${props.wsPath}`)
  ws.binaryType = 'arraybuffer'
  wsState.value = '连接中…'
  ws.onopen = () => {
    wsState.value = '已连接'
    log(`WebSocket 已连接：${props.wsPath}`)
  }
  ws.onclose = () => {
    wsState.value = '已断开'
    log('WebSocket 已断开')
  }
  ws.onerror = () => {
    wsState.value = '连接失败'
    log(`WebSocket 连接失败（请确认后端 ${props.port || '8112'} 已启动）`)
  }
  ws.onmessage = event => {
    try {
      const data = JSON.parse(event.data as string)
      switch (data.type) {
        case 'connected':
          log(`服务端已就绪（模式：${data.mode}）`)
          break
        case 'stt_chunk':
        case 'stt_output':
          log(`识别：${data.transcript}`)
          break
        case 'agent_chunk':
          log(`助手：${data.text}`)
          break
        case 'agent_end':
          log('助手回答结束，开始合成语音…')
          break
        case 'tts_chunk':
          playPcmBase64(data.audio)
          break
        case 'error':
          log(`错误：${data.message}`)
          break
        default:
          log(`事件：${event.data}`)
      }
    } catch {
      log('无法解析事件：' + event.data)
    }
  }
}

function disconnect() {
  ws?.close()
  ws = null
}

function sendText() {
  const text = input.value.trim()
  if (!text) return
  if (!ws || ws.readyState !== WebSocket.OPEN) {
    log('WebSocket 未连接，请先点击「连接 WebSocket」')
    return
  }
  log(`我：${text}`)
  ws.send(text)
  input.value = ''
}

function downsampleTo16k(inputData: Float32Array, inputRate: number): Int16Array {
  const targetRate = 16000
  const ratio = inputRate / targetRate
  const newLength = Math.floor(inputData.length / ratio)
  const result = new Int16Array(newLength)
  for (let i = 0; i < newLength; i++) {
    const sample = inputData[Math.floor(i * ratio)]
    const s = Math.max(-1, Math.min(1, sample))
    result[i] = s < 0 ? s * 0x8000 : s * 0x7fff
  }
  return result
}

async function startRecord() {
  try {
    mediaStream = await navigator.mediaDevices.getUserMedia({ audio: true })
    const ctx = ensureAudioCtx()
    sourceNode = ctx.createMediaStreamSource(mediaStream)
    processor = ctx.createScriptProcessor(4096, 1, 1)
    pcmChunks = []
    processor.onaudioprocess = event => {
      const inputData = event.inputBuffer.getChannelData(0)
      pcmChunks.push(downsampleTo16k(inputData, ctx.sampleRate))
    }
    sourceNode.connect(processor)
    processor.connect(ctx.destination)
    recording.value = true
    log('开始录音，点击「停止并发送」结束')
  } catch (e) {
    log('无法使用麦克风：' + (e as Error).message)
  }
}

function stopRecordAndSend() {
  recording.value = false
  processor?.disconnect()
  sourceNode?.disconnect()
  mediaStream?.getTracks().forEach(track => track.stop())
  processor = null
  sourceNode = null
  mediaStream = null
  if (!pcmChunks.length) {
    log('没有录到音频')
    return
  }
  const total = pcmChunks.reduce((sum, c) => sum + c.length, 0)
  const merged = new Int16Array(total)
  let offset = 0
  for (const chunk of pcmChunks) {
    merged.set(chunk, offset)
    offset += chunk.length
  }
  pcmChunks = []
  if (!ws || ws.readyState !== WebSocket.OPEN) {
    log('WebSocket 未连接，无法发送音频')
    return
  }
  log(`发送音频 ${merged.byteLength} 字节（PCM 16k 二进制帧）`)
  ws.send(merged.buffer)
}

async function tryTts() {
  const text = input.value.trim() || '您好，请问有什么可以帮您？'
  try {
    ensureAudioCtx()
    const res = await fetch(`${props.base}${ttsPath}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text })
    })
    const data = await res.json()
    if (data.success === false) {
      log('语音合成失败：' + (data.error || '未知错误'))
      return
    }
    log(`语音合成成功，${data.audioBase64 ? atob(data.audioBase64).length : 0} 字节 PCM`)
    if (data.audioBase64) playPcmBase64(data.audioBase64)
  } catch (e) {
    log('语音合成请求失败：' + (e as Error).message)
  }
}

onMounted(async () => {
  try {
    const res = await fetch(`${props.base}/voice/status`)
    status.value = await res.json()
    apiKeyConfigured.value = !!status.value?.apiKeyConfigured
  } catch {
    status.value = null
  }
})

onBeforeUnmount(() => {
  disconnect()
  processor?.disconnect()
  mediaStream?.getTracks().forEach(track => track.stop())
  audioCtx?.close()
})
</script>

<template>
  <div class="agent-card voice-panel">
    <div class="agent-card-head">
      <div class="agent-card-title">
        语音助手调试
        <span class="agent-card-sub">WebSocket 文本帧 / 二进制帧（PCM 16k）</span>
      </div>
      <div class="voice-eps">
        <EndpointTag method="WS" :path="wsPath" :port="port" :proxy="wsPath" desc="文本帧发送问题；二进制帧发送 PCM 16k 音频；服务端推送 JSON 事件" />
        <EndpointTag method="POST" :path="ttsPath" :port="port" :proxy="`${base}${ttsPath}`" desc="只做语音合成（试听）" />
        <EndpointTag method="GET" path="/voice/status" :port="port" :proxy="`${base}/voice/status`" desc="查询两套语音实现与 API Key 配置状态" />
      </div>
    </div>
    <p class="voice-intro">{{ intro }}</p>
    <p v-if="!apiKeyConfigured" class="voice-warn">
      未检测到 <code>AI_DASHSCOPE_API_KEY</code>，语音识别与语音合成将不可用，请先在环境变量中配置。
    </p>

    <div class="voice-toolbar">
      <div class="voice-actions">
        <button
          v-if="wsState !== '已连接'"
          class="btn primary"
          :disabled="wsState === '连接中…'"
          title="连接 WebSocket"
          @click="connect"
        >
          连接 WebSocket
        </button>
        <button v-else class="btn" title="断开当前连接" @click="disconnect">断开连接</button>
        <span class="voice-divider"></span>
        <button class="btn" :disabled="wsState !== '已连接' || recording" title="浏览器采集并重采样为 PCM 16k" @click="startRecord">开始录音</button>
        <button class="btn" :disabled="!recording" title="停止录音并通过二进制帧发送" @click="stopRecordAndSend">停止并发送</button>
        <span class="voice-divider"></span>
        <button class="btn" :disabled="wsState !== '已连接'" title="调用 TTS 接口试听" @click="tryTts">文字转语音试听</button>
        <button class="btn ghost" title="仅清空页面日志" @click="logs = []">清空日志</button>
      </div>
      <span class="voice-state" :class="{ ok: wsState === '已连接', warn: wsState === '连接失败' }">
        <i class="voice-dot"></i>{{ wsState }}
      </span>
    </div>

    <div class="voice-compose">
      <div class="presets voice-presets">
        <span class="presets-label">示例：</span>
        <button v-for="ex in presets" :key="ex" class="preset" @click="usePreset(ex)">
          {{ ex }}
        </button>
      </div>
      <div class="voice-input-row">
        <input v-model="input" placeholder="输入文本，回车发送到 Agent（服务端会把回答合成语音返回）" @keydown.enter="sendText" />
        <button class="btn primary" :disabled="wsState !== '已连接'" @click="sendText">发送文本</button>
      </div>
    </div>

    <details class="request-details">
      <summary>查看本页 WebSocket / HTTP 接口约定</summary>
      <pre class="trace-json">WebSocket：{{ wsPath }}（前端由 Vite 代理 /ws/voice → localhost:{{ port || 8112 }}）
  客户端 → 服务端：文本帧 = 用户文本；二进制帧 = PCM 16k 单声道音频
  服务端 → 客户端（JSON 文本帧）：
    {{ '{' }}"type":"stt_output","transcript":"识别文本"{{ '}' }}
    {{ '{' }}"type":"agent_chunk","text":"助手回答"{{ '}' }}
    {{ '{' }}"type":"agent_end"{{ '}' }}
    {{ '{' }}"type":"tts_chunk","audio":"base64(PCM 16k)","format":"pcm","sampleRate":16000{{ '}' }}
    {{ '{' }}"type":"error","message":"错误信息"{{ '}' }}

HTTP 接口：
  POST {{ base }}{{ chatPath }}   {"message":"查一下预订 0001 的详情","threadId":"voice-demo-1"}
  POST {{ base }}{{ ttsPath }}    {"text":"您好，请问有什么可以帮您？"}
  GET  {{ base }}/voice/status</pre>
    </details>

    <div class="voice-log-section">
      <div class="voice-log-head">
        <span class="voice-log-title">事件日志</span>
        <span class="voice-log-sub">识别文本 / Agent 回答 / 语音合成事件</span>
      </div>
      <div class="voice-logs">
        <div v-if="!logs.length" class="empty">连接后发送文本或录音，这里会显示识别文本、Agent 回答与语音合成事件</div>
        <div v-for="(line, i) in logs" :key="i" class="voice-log-line">{{ line }}</div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.voice-panel { margin-bottom: 0; }
.voice-eps { display: flex; flex-wrap: wrap; gap: 6px; justify-content: flex-end; }
.voice-intro { margin: 0 0 10px; color: #6b7280; font-size: 12px; line-height: 1.7; }
.voice-warn { margin: 0 0 10px; padding: 8px 10px; background: #fef3c7; color: #92400e; border-radius: 6px; font-size: 12px; }
.voice-warn code { background: #fde68a; padding: 1px 4px; border-radius: 4px; }

.voice-toolbar {
  display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap;
  padding: 10px 12px; background: #f8fafc; border: 1px solid #e5e7eb; border-radius: 8px;
}
.voice-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.voice-actions .btn { padding: 6px 12px; font-size: 12px; }
.voice-actions .btn.primary { padding: 6px 14px; }
.voice-actions .btn.ghost { border-color: transparent; background: transparent; color: #6b7280; }
.voice-actions .btn.ghost:hover:not(:disabled) { background: #eef2f7; color: #374151; }
.voice-divider { width: 1px; height: 18px; background: #e5e7eb; margin: 0 2px; }
.voice-state { display: inline-flex; align-items: center; gap: 6px; font-size: 12px; color: #6b7280; white-space: nowrap; }
.voice-dot { width: 7px; height: 7px; border-radius: 50%; background: #9ca3af; display: inline-block; }
.voice-state.ok { color: #059669; font-weight: 600; }
.voice-state.ok .voice-dot { background: #10b981; box-shadow: 0 0 0 3px rgba(16, 185, 129, .15); }
.voice-state.warn { color: #b91c1c; }
.voice-state.warn .voice-dot { background: #ef4444; }

.voice-compose { margin-top: 10px; padding: 10px 12px; background: #f8fafc; border: 1px solid #e5e7eb; border-radius: 8px; }
.voice-presets { align-items: center; margin: 0 0 8px; }
.voice-presets .presets-label { font-size: 12px; color: #6b7280; }
.voice-input-row { display: flex; gap: 8px; align-items: center; margin: 0; }
.voice-input-row input {
  flex: 1; min-width: 200px; border: 1px solid #d1d5db; border-radius: 6px;
  padding: 8px 10px; font-size: 13px; font-family: inherit; background: #fff;
}
.voice-input-row .btn { padding: 8px 16px; white-space: nowrap; }

.voice-log-section { margin-top: 12px; padding-top: 10px; border-top: 1px dashed #e5e7eb; }
.voice-log-head { display: flex; align-items: baseline; gap: 8px; margin-bottom: 8px; }
.voice-log-title { font-size: 13px; font-weight: 600; color: #111827; }
.voice-log-sub { font-size: 12px; color: #6b7280; }
.voice-logs {
  background: #0f172a; color: #e2e8f0; border-radius: 8px; padding: 12px;
  min-height: 160px; max-height: 360px; overflow-y: auto; display: flex; flex-direction: column; gap: 4px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; line-height: 1.6;
}
.voice-logs .empty { color: #64748b; margin: auto; }
.voice-log-line { white-space: pre-wrap; word-break: break-word; }
</style>
