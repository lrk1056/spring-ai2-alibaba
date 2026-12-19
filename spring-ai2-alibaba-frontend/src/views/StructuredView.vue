<script setup lang="ts">
import { ref } from 'vue'
import LoadingState from '../components/LoadingState.vue'
import ApiModeTabs from '../components/ApiModeTabs.vue'
import type { ApiMode } from '../components/apiMode'
import ErrorTip from '../components/ErrorTip.vue'
import { api } from '../api/courses'

const text = ref('生成一位演员及其 3 部代表作')
const result = ref('')
const loading = ref(false)
const error = ref('')
const mode = ref('bean')

type StructuredMode = ApiMode & { path: string; needsText: boolean }

const modes: StructuredMode[] = [
  { key: 'bean', name: 'Bean 映射', label: 'GET /structured/bean', desc: '把模型结果绑定到单个 Bean；需要 text 参数。', path: '/structured/bean', needsText: true },
  { key: 'list', name: 'List 映射', label: 'GET /structured/list', desc: '把模型结果绑定到 List<Bean>，由接口内置提示词生成数据。', path: '/structured/list', needsText: false },
  { key: 'map', name: 'Map 映射', label: 'GET /structured/map', desc: '把模型结果绑定到 Map，由接口内置提示词生成数据。', path: '/structured/map', needsText: false },
  { key: 'native', name: '原生 JSON', label: 'GET /structured/native', desc: '演示模型原生 JSON 输出模式；需要 text 参数。', path: '/structured/native', needsText: true },
  { key: 'converter', name: 'Converter 转换', label: 'GET /structured/converter', desc: '使用 Converter 把模型文本转换为目标对象；需要 text 参数。', path: '/structured/converter', needsText: true }
]

const current = () => modes.find((item) => item.key === mode.value)!

async function run() {
  const selected = current()
  error.value = ''
  loading.value = true
  result.value = ''
  try {
    const params = selected.needsText ? { text: text.value } : {}
    const res = await api.structured.get(selected.path, { params })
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
    <p class="tip">课程3 演示结构化输出：Bean / List / Map / 原生 JSON / Converter。结构化结果需要一次性校验，因此这些接口保持同步返回。</p>
    <ApiModeTabs v-model="mode" :modes="modes" />
    <div class="input-row">
      <textarea v-model="text" rows="2" :disabled="!current().needsText" />
      <button class="btn primary" :disabled="loading" @click="run">调用</button>
    </div>
    <LoadingState v-if="loading" text="正在生成结构化结果..." />
    <pre v-if="result" class="result-json">{{ result }}</pre>
    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>
