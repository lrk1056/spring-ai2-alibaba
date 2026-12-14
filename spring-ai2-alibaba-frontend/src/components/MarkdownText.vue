<script setup lang="ts">
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'

const props = defineProps<{ content: string }>()

marked.setOptions({ gfm: true, breaks: true })

/** 模型输出可能是流式未闭合的 Markdown，marked 能容错；渲染后统一做 XSS 清洗 */
const html = computed(() =>
  DOMPurify.sanitize(marked.parse(props.content, { async: false }) as string)
)
</script>

<template>
  <div class="markdown" v-html="html"></div>
</template>
