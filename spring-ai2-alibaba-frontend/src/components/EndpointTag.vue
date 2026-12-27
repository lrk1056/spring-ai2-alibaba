<script setup lang="ts">
import { computed } from 'vue'

/**
 * 后端接口标签：用于把前端按钮/区域与后端 endpoint 关联起来，辅助对照学习。
 * 显示：METHOD /path :port，鼠标悬浮可看后端完整地址与前端代理地址。
 */
const props = defineProps<{
  method: string
  path: string
  port?: string | number
  proxy?: string
  desc?: string
}>()

const methodKey = computed(() => props.method.toLowerCase())
const tip = computed(() => {
  const lines = [`后端接口：${props.method} ${props.path}`]
  if (props.port) lines.push(`服务端口：${props.port}`)
  if (props.proxy) lines.push(`前端代理：${props.proxy}`)
  if (props.desc) lines.push(`说明：${props.desc}`)
  return lines.join('\n')
})
</script>

<template>
  <span class="ep-tag" :class="methodKey" :title="tip">
    <span class="ep-method">{{ method }}</span>
    <code class="ep-path">{{ path }}</code>
    <span v-if="port" class="ep-port">:{{ port }}</span>
  </span>
</template>

<style scoped>
.ep-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 1px 8px;
  border-radius: 999px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  font-size: 11px;
  line-height: 1.7;
  white-space: nowrap;
  vertical-align: middle;
}
.ep-method { font-weight: 700; font-size: 10px; letter-spacing: .02em; }
.ep-tag.get .ep-method { color: #047857; }
.ep-tag.post .ep-method { color: #1d4ed8; }
.ep-tag.ws .ep-method { color: #6d28d9; }
.ep-tag.init .ep-method { color: #b45309; }
.ep-path { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; color: #334155; font-size: 11px; }
.ep-port { color: #94a3b8; font-size: 10px; }
</style>
