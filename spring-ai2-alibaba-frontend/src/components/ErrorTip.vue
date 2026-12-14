<script setup lang="ts">
defineProps<{ message: string }>()
defineEmits<{ (e: 'close'): void }>()
</script>

<template>
  <div v-if="message" class="error-tip">
    <span>⚠ {{ message }}</span>
    <button @click="$emit('close')">×</button>
  </div>
</template>
