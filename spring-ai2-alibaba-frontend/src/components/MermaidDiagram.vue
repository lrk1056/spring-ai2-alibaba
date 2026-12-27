<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import mermaid from 'mermaid'

/**
 * Mermaid 流程图渲染组件：把后端导出的 Mermaid 文本渲染成 SVG。
 * 使用 mermaid npm 依赖离线渲染，不需要额外服务。
 */
const props = defineProps<{
  code: string
}>()

const container = ref<HTMLElement | null>(null)
const errorMsg = ref('')
let renderSeq = 0

mermaid.initialize({
  startOnLoad: false,
  securityLevel: 'strict',
  theme: 'default',
  flowchart: { useMaxWidth: true, htmlLabels: true }
})

async function renderDiagram() {
  if (!container.value) return
  const code = props.code.trim()
  errorMsg.value = ''
  if (!code) {
    container.value.innerHTML = ''
    return
  }
  const seq = ++renderSeq
  const id = `mermaid-${Date.now()}-${seq}`
  try {
    const { svg } = await mermaid.render(id, code)
    // 渲染期间代码已变化时丢弃旧结果，避免闪烁或错图
    if (seq !== renderSeq || !container.value) return
    container.value.innerHTML = svg
  } catch (e) {
    if (seq !== renderSeq) return
    container.value.innerHTML = ''
    errorMsg.value = `Mermaid 渲染失败：${(e as Error).message}`
  }
}

onMounted(renderDiagram)
watch(() => props.code, renderDiagram)
</script>

<template>
  <div class="mermaid-diagram">
    <p v-if="errorMsg" class="mermaid-error">❌ {{ errorMsg }}</p>
    <div ref="container" class="mermaid-canvas"></div>
  </div>
</template>

<style scoped>
.mermaid-diagram { width: 100%; overflow-x: auto; }
.mermaid-canvas { display: flex; justify-content: center; min-height: 80px; padding: 8px 0; }
.mermaid-canvas :deep(svg) { max-width: 100%; height: auto; }
.mermaid-error { margin: 0 0 8px; color: #b91c1c; font-size: 13px; }
</style>
