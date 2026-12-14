<script setup lang="ts">
import { computed } from 'vue'
import MarkdownText from './MarkdownText.vue'
import JsonBlock from './JsonBlock.vue'
import type { ChatTrace, RawChatStream } from '../api/types'

const CURSOR = '<span class="cursor">▌</span>'

export interface Message {
  role: 'user' | 'assistant'
  content: string
  /** 课程1：该条回答对应的真实请求 / 响应快照，点击后展开 JSON */
  trace?: ChatTrace | null
  /** 课程1：/chat/stream-chat-response 的原始 ChatResponse 分片汇总 */
  raw?: RawChatStream | null
}
const props = defineProps<{ messages: Message[]; streaming?: boolean }>()

/** 接口类回答常见形态是整段 JSON：能解析就交给 JsonBlock，避免被当成 Markdown 纯文本压成一行行散字 */
function parseJson(text: string): unknown | undefined {
  const trimmed = text.trim()
  if (!trimmed.startsWith('{') && !trimmed.startsWith('[')) return undefined
  try {
    return JSON.parse(trimmed)
  } catch {
    return undefined
  }
}

const parsedJson = computed(() =>
  props.messages.map((m) => (m.role === 'assistant' && !m.content.includes('```') ? parseJson(m.content) : undefined))
)

function jsonMeta(value: unknown, source: string): string {
  const shape = Array.isArray(value)
    ? `数组 · ${value.length} 项`
    : value && typeof value === 'object'
      ? `对象 · ${Object.keys(value as object).length} 个字段`
      : typeof value
  return `${shape} · ${source.trim().length} 字符`
}
</script>

<template>
  <div class="message-list">
    <slot v-if="messages.length === 0" name="empty">
      <div class="empty">还没有消息，输入问题开始对话吧。</div>
    </slot>
    <div v-for="(m, i) in messages" :key="i" class="message" :class="m.role">
      <div class="role">{{ m.role === 'user' ? '你' : 'AI' }}</div>
      <div class="content">
        <div class="bubble" :class="{ 'json-bubble': parsedJson[i] !== undefined }">
          <JsonBlock
            v-if="parsedJson[i] !== undefined"
            title="接口响应 JSON"
            :value="parsedJson[i]"
            :meta="jsonMeta(parsedJson[i], m.content)"
          />
          <MarkdownText
            v-else-if="m.role === 'assistant'"
            :content="m.content + (streaming && i === messages.length - 1 ? CURSOR : '')"
          />
          <template v-else>{{ m.content }}</template>
        </div>
        <details v-if="m.trace" class="trace">
          <summary>查看请求 / 响应 JSON</summary>
          <JsonBlock title="请求 request" :value="m.trace.request" />
          <JsonBlock
            title="响应 response"
            :value="m.trace.response"
            :meta="`${m.trace.response.elapsedMs} ms · ${m.trace.response.chunks} 个分片 · finishReason=${m.trace.response.finishReason || '—'} · tokens=${m.trace.response.usage?.totalTokens ?? '—'}`"
          />
        </details>
        <details v-if="m.raw" class="trace">
          <summary>查看原始 ChatResponse 流（请求 / 响应）</summary>
          <JsonBlock title="请求 request（前端实际发送）" :value="m.raw.request" />
          <JsonBlock
            title="响应 response"
            :value="{ content: m.raw.content, chunks: m.raw.chunks }"
            :meta="`${m.raw.chunks.length} 个 ChatResponse 分片`"
          />
        </details>
      </div>
    </div>
  </div>
</template>
