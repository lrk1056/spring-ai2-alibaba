<script setup lang="ts">
import { computed } from 'vue'
import type { ApiMode } from './apiMode'

const props = defineProps<{
  modes: ApiMode[]
  modelValue: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
}>()

const current = computed(() => props.modes.find((mode) => mode.key === props.modelValue))
</script>

<template>
  <div class="api-mode-tabs">
    <div class="mode-row">
      <span class="api-mode-label">接口</span>
      <button
        v-for="mode in modes"
        :key="mode.key"
        type="button"
        class="tab"
        :class="{ active: mode.key === modelValue }"
        @click="emit('update:modelValue', mode.key)"
      >
        {{ mode.label }}
      </button>
    </div>
    <p class="mode-hint">{{ current?.desc }}</p>
  </div>
</template>
