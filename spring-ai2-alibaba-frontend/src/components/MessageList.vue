<script setup lang="ts">
export interface Message {
  role: 'user' | 'assistant'
  content: string
}
defineProps<{ messages: Message[]; streaming?: boolean }>()
</script>

<template>
  <div class="message-list">
    <div v-if="messages.length === 0" class="empty">还没有消息，输入问题开始对话吧。</div>
    <div v-for="(m, i) in messages" :key="i" class="message" :class="m.role">
      <div class="role">{{ m.role === 'user' ? '你' : 'AI' }}</div>
      <div class="bubble">{{ m.content }}<span v-if="streaming && i === messages.length - 1" class="cursor">▌</span></div>
    </div>
  </div>
</template>
