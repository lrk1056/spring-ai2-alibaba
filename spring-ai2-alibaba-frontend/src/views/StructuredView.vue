<script setup lang="ts">
import { ref } from 'vue'
import LoadingState from '../components/LoadingState.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api } from '../api/courses'

const text = ref('生成一位演员及其 3 部代表作')
const result = ref('')
const loading = ref(false)
const error = ref('')
const tabs = ['bean', 'list', 'map', 'converter'] as const
const active = ref<(typeof tabs)[number]>('bean')

async function run() {
  error.value = ''
  loading.value = true
  result.value = ''
  try {
    const params = active.value === 'list' || active.value === 'map' ? {} : { text: text.value }
    const res = await api.structured.get(`/structured/${active.value}`, { params })
    result.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data, null, 2)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="view">
    <p class="tip">课程3 演示结构化输出：模型结果绑定为 Bean / List / Map 或经 Converter 转换。</p>
    <div class="mode-row">
      <button v-for="t in tabs" :key="t" class="tab" :class="{ active: active === t }" @click="active = t">{{ t }}</button>
    </div>
    <div class="input-row">
      <textarea v-model="text" rows="2" :disabled="active === 'list' || active === 'map'" />
      <button class="btn primary" :disabled="loading" @click="run">调用</button>
    </div>
    <LoadingState v-if="loading" text="正在生成结构化结果..." />
    <pre v-if="result" class="result-json">{{ result }}</pre>
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
