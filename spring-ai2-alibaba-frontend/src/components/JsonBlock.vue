<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import DOMPurify from 'dompurify'

const ENTITIES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;' }

/** 轻量 JSON 高亮：先转义 HTML，再把键/字符串/数字/布尔分别包一层 span */
function highlightJson(source: string): string {
  const escaped = source.replace(/[&<>]/g, (c) => ENTITIES[c])
  const marked = escaped.replace(
    /("(?:\\.|[^"\\])*")(\s*:)?|\b(true|false|null)\b|(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)/g,
    (match, str: string | undefined, colon: string | undefined, literal: string | undefined, num: string | undefined) => {
      if (str) {
        return colon ? `<span class="j-key">${str}</span>${colon}` : `<span class="j-str">${str}</span>`
      }
      if (literal) {
        return `<span class="j-${literal === 'null' ? 'null' : 'bool'}">${literal}</span>`
      }
      return `<span class="j-num">${num ?? match}</span>`
    }
  )
  return DOMPurify.sanitize(marked)
}

const props = withDefaults(
  defineProps<{
    title: string
    value: unknown
    meta?: string
    defaultOpen?: boolean
  }>(),
  {
    meta: '',
    defaultOpen: true
  }
)

const open = ref(props.defaultOpen)
const copied = ref(false)
const text = computed(() => JSON.stringify(props.value, null, 2) ?? String(props.value))
const html = computed(() => highlightJson(text.value))
let copiedTimer: number | undefined

function fallbackCopy(value: string) {
  const textarea = document.createElement('textarea')
  textarea.value = value
  textarea.style.position = 'fixed'
  textarea.style.opacity = '0'
  document.body.appendChild(textarea)
  textarea.select()
  document.execCommand('copy')
  textarea.remove()
}

async function copy() {
  try {
    if (!navigator.clipboard?.writeText) {
      throw new Error('clipboard unavailable')
    }
    await navigator.clipboard.writeText(text.value)
  } catch {
    fallbackCopy(text.value)
  }
  copied.value = true
  window.clearTimeout(copiedTimer)
  copiedTimer = window.setTimeout(() => {
    copied.value = false
  }, 1500)
}

onBeforeUnmount(() => window.clearTimeout(copiedTimer))
</script>

<template>
  <div class="json-block">
    <div class="json-head">
      <button class="json-toggle" type="button" :aria-expanded="open" @click="open = !open">
        <span class="json-chevron" :class="{ open }" aria-hidden="true">▶</span>
        <span>{{ title }}</span>
        <span v-if="meta" class="trace-meta">{{ meta }}</span>
      </button>
      <button class="json-copy" type="button" @click="copy">{{ copied ? '已复制' : '复制' }}</button>
    </div>
    <pre v-show="open" class="trace-json" v-html="html"></pre>
  </div>
</template>
