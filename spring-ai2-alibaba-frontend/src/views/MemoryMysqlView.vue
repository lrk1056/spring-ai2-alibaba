<script setup lang="ts">
import SessionViewBase from './SessionViewBase.vue'
import { api, streamUrls } from '../api/courses'
</script>

<template>
  <SessionViewBase title="课程6 MySQL 会话记忆" :api="api.sessionMysql" :stream-url="streamUrls.sessionMysql" prefix="/memory/mysql" :sync-enabled="false" />
</template>
