<script setup lang="ts">
import SessionViewBase from './SessionViewBase.vue'
import { api, streamUrls } from '../api/courses'
</script>

<template>
  <SessionViewBase title="课程5 Redis 会话记忆" :api="api.sessionRedis" :stream-url="streamUrls.sessionRedis" prefix="/memory/redis" :sync-enabled="false" />
</template>
