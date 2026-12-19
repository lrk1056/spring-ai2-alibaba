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
        :class="{ active: mode.key === modelValue, 'has-name': mode.name }"
        :title="mode.desc"
        @click="emit('update:modelValue', mode.key)"
      >
        <template v-if="mode.name">
          <span class="tab-name">{{ mode.name }}</span>
          <span class="tab-path">{{ mode.label }}</span>
        </template>
        <template v-else>{{ mode.label }}</template>
      </button>
    </div>
    <p class="mode-hint">{{ current?.desc }}</p>
  </div>
</template>
