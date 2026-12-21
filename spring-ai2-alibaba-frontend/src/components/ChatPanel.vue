<script setup lang="ts">
import { ref } from 'vue'

const props = defineProps<{
  modelValue: string
  placeholder?: string
  loading?: boolean
  presetQuestions?: string[]
  /** 可选：发送按钮内展示的后端 endpoint 徽标文字（如 GET /es/rag/chat/stream），便于调试对照 */
  endpointLabel?: string
}>()
const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'send'): void
  (e: 'stop'): void
}>()

const local = ref(props.modelValue)
function onInput(e: Event) {
  local.value = (e.target as HTMLTextAreaElement).value
  emit('update:modelValue', local.value)
}
function usePreset(q: string) {
  local.value = q
  emit('update:modelValue', q)
}
</script>

<template>
  <div class="chat-panel">
    <div v-if="presetQuestions?.length" class="presets">
      <button v-for="q in presetQuestions" :key="q" class="preset" @click="usePreset(q)">{{ q }}</button>
    </div>
    <div class="input-row">
      <textarea
        :value="modelValue"
        @input="onInput"
        :placeholder="placeholder || '输入问题，Enter 发送，Shift+Enter 换行'"
        rows="3"
        @keydown.enter.exact.prevent="emit('send')"
      />
      <div class="actions">
        <button class="btn primary" :disabled="loading || !modelValue" @click="emit('send')">
          发送
          <span v-if="endpointLabel" class="endpoint">{{ endpointLabel }}</span>
        </button>
        <button v-if="loading" class="btn danger" @click="emit('stop')">停止</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.endpoint {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 10px;
  color: #fff;
  background: rgba(255, 255, 255, 0.22);
  border-radius: 4px;
  padding: 1px 5px;
  margin-left: 4px;
  white-space: nowrap;
}
</style>
