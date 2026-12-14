<script setup lang="ts">
import SessionViewBase from './SessionViewBase.vue'
import { api, streamUrls } from '../api/courses'
</script>

<template>
  <SessionViewBase title="课程4 内存会话记忆" :api="api.session" :stream-url="streamUrls.session" prefix="/memory" />
</template>
