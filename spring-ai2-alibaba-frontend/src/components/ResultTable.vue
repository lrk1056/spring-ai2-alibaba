<script setup lang="ts">
defineProps<{ rows: Record<string, unknown>[]; columns?: string[] }>()

function format(v: unknown): string {
  if (v === null || v === undefined) return ''
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}
</script>

<template>
  <div class="result-table">
    <div v-if="!rows.length" class="empty">暂无数据</div>
    <table v-else>
      <thead>
        <tr>
          <th v-for="col in columns || Object.keys(rows[0])" :key="col">{{ col }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, i) in rows" :key="i">
          <td v-for="col in columns || Object.keys(row)" :key="col">{{ format(row[col]) }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
