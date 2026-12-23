<script setup lang="ts">
import { RouterLink, useRoute } from 'vue-router'

const route = useRoute()

const courses = [
  { path: '/class1', label: '课程1 基础聊天', desc: '同步 / 流式 / Advisor' },
  { path: '/class2', label: '课程2 提示词', desc: '系统 / 用户 / 模板' },
  { path: '/class3', label: '课程3 结构化输出', desc: 'Bean / List / Map' },
  { path: '/class4', label: '课程4 内存会话', desc: 'Session API' },
  { path: '/class5', label: '课程5 Redis 会话', desc: '持久化 + 降级' },
  { path: '/class6', label: '课程6 MySQL 会话', desc: 'MyBatis-Plus' },
  { path: '/class7', label: '课程7 Tools 调用', desc: '@Tool / 查库' },
  { path: '/class8', label: '课程8 MCP', desc: 'Server / Client / 降级' },
  { path: '/class9', label: '课程9 向量检索', desc: '内存 / Redis' },
  { path: '/class10', label: '课程10 技能 Skill', desc: 'SKILL.md / 渐进披露' },
  { path: '/class11', label: '课程11 Milvus RAG', desc: '文档 CRUD / 向量问答' },
  { path: '/class12', label: '课程12 决策模型', desc: '选择 / 是非 / 评分' },
  { path: '/class13', label: '课程13 RAG 问答', desc: 'Redis / 多格式文档 / 问答' },
  { path: '/class14', label: '课程14 百炼 Agent', desc: '应用 ID / 合规审核 / SSE' },
  { path: '/class15', label: '课程15 多模态', desc: '生图 / TTS / ASR' },
  { path: '/class16', label: '课程16 质量评估', desc: 'RAG 问答 / LLM 裁判' },
  { path: '/class17', label: '课程17 沙箱工具', desc: 'Docker 沙箱 / Python / 浏览器' },
  { path: '/class18', label: '课程18 ES混合检索', desc: 'BM25+kNN / HyDE / Rerank' },
  { path: '/class19', label: '课程19 NL2SQL查库', desc: '生成 SQL / 只读校验 / H2' },
  { path: '/class20', label: '课程20 NL2SQL 编排', desc: 'Schema 召回 / Graph 编排 / 知识库' }
]
</script>

<template>
  <div class="layout">
    <aside class="sidebar">
      <div class="brand">
        <h1>Spring AI Alibaba</h1>
        <p>分阶段学习演示台</p>
      </div>
      <nav>
        <RouterLink
          v-for="c in courses"
          :key="c.path"
          :to="c.path"
          class="nav-item"
          :class="{ active: route.path === c.path }"
        >
          <span class="nav-label">{{ c.label }}</span>
          <span class="nav-desc">{{ c.desc }}</span>
        </RouterLink>
      </nav>
      <div class="sidebar-foot">JDK 21 · Spring Boot 4.2.0 · v2.1.0.1</div>
    </aside>
    <main class="content">
      <div v-if="!route.meta.hideHeader" class="content-head">
        <h2>{{ route.meta.title }}</h2>
        <span class="badge">Vue3 + TypeScript</span>
      </div>
      <div class="content-body">
        <slot />
      </div>
    </main>
  </div>
</template>
