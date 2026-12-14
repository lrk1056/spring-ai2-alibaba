<script setup lang="ts">
defineProps<{ text?: string }>()
</script>

<template>
  <div class="loading"><span class="spinner" />{{ text || '处理中...' }}</div>
</template>
