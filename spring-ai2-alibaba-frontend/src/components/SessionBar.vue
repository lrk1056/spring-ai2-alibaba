<script setup lang="ts">
defineProps<{ sessionId: string; userId: string }>()
const emit = defineEmits<{
  (e: 'update:sessionId', value: string): void
  (e: 'update:userId', value: string): void
}>()
</script>

<template>
  <div class="session-bar">
    <label>会话 ID
      <input :value="sessionId" @input="emit('update:sessionId', ($event.target as HTMLInputElement).value)" />
    </label>
    <label>用户 ID
      <input :value="userId" @input="emit('update:userId', ($event.target as HTMLInputElement).value)" />
    </label>
  </div>
</template>
