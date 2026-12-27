<script setup lang="ts">
import { computed, onMounted, reactive, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

const route = useRoute()

interface CourseItem {
  path: string
  label: string
  desc: string
}

interface CourseGroup {
  id: string
  title: string
  desc: string
  courses: CourseItem[]
}

/** 课程分组：按学习阶段递增排列，新增课程时在对应分组追加一条即可 */
const groups: CourseGroup[] = [
  {
    id: 'basics',
    title: '基础入门',
    desc: '课程 1–6 · 对话 / 提示词 / 记忆',
    courses: [
      { path: '/class1', label: '课程1 基础聊天', desc: '同步 / 流式 / Advisor' },
      { path: '/class2', label: '课程2 提示词', desc: '系统 / 用户 / 模板' },
      { path: '/class3', label: '课程3 结构化输出', desc: 'Bean / List / Map' },
      { path: '/class4', label: '课程4 内存会话', desc: 'Session API' },
      { path: '/class5', label: '课程5 Redis 会话', desc: '持久化 + 降级' },
      { path: '/class6', label: '课程6 MySQL 会话', desc: 'MyBatis-Plus' }
    ]
  },
  {
    id: 'tools-retrieval',
    title: '工具与检索',
    desc: '课程 7–11 · Tools / MCP / RAG',
    courses: [
      { path: '/class7', label: '课程7 Tools 调用', desc: '@Tool / 查库' },
      { path: '/class8', label: '课程8 MCP', desc: 'Server / Client / 降级' },
      { path: '/class9', label: '课程9 向量检索', desc: '内存 / Redis' },
      { path: '/class10', label: '课程10 技能 Skill', desc: 'SKILL.md / 渐进披露' },
      { path: '/class11', label: '课程11 Milvus RAG', desc: '文档 CRUD / 向量问答' }
    ]
  },
  {
    id: 'advanced',
    title: '进阶与编排',
    desc: '课程 12–14 · 决策 / 知识库 / Agent',
    courses: [
      { path: '/class12', label: '课程12 决策模型', desc: '选择 / 是非 / 评分' },
      { path: '/class13', label: '课程13 RAG 问答', desc: 'Redis / 多格式文档 / 问答' },
      { path: '/class14', label: '课程14 百炼 Agent', desc: '应用 ID / 合规审核 / SSE' }
    ]
  },
  {
    id: 'multimodal',
    title: '多模态与工程化',
    desc: '课程 15–17 · 多模态 / 评估 / 沙箱',
    courses: [
      { path: '/class15', label: '课程15 多模态', desc: '生图 / TTS / ASR' },
      { path: '/class16', label: '课程16 质量评估', desc: 'RAG 问答 / LLM 裁判' },
      { path: '/class17', label: '课程17 沙箱工具', desc: 'Docker 沙箱 / Python / 浏览器' }
    ]
  },
  {
    id: 'retrieval-ops',
    title: '高级检索与可观测',
    desc: '课程 18–22 · 混合检索 / NL2SQL / 可观测',
    courses: [
      { path: '/class18', label: '课程18 ES混合检索', desc: 'BM25+kNN / HyDE / Rerank' },
      { path: '/class19', label: '课程19 NL2SQL查库', desc: '生成 SQL / 只读校验 / H2' },
      { path: '/class20', label: '课程20 NL2SQL 编排', desc: 'Schema 召回 / Graph 编排 / 知识库' },
      { path: '/class21', label: '课程21 可观测性', desc: 'Observation / Zipkin / 自定义 Handler' },
      { path: '/class22', label: '课程22 MCP 鉴权', desc: '自定义 Header / API Key / OAuth2' }
    ]
  },
  {
    id: 'agent',
    title: 'Agent 与语音助手',
    desc: '课程 23–31 · ReAct / A2A / 语音',
    courses: [
      { path: '/class23', label: '课程23 ReactAgent', desc: '工具读写 / 记忆 / 日志拦截器' },
      { path: '/class24', label: '课程24 RAG Agent', desc: '知识检索工具 / 自主检索' },
      { path: '/class25', label: '课程25 SQL Agent', desc: 'NL2SQL / 只读校验 / H2' },
      { path: '/class26', label: '课程26 Skills Agent', desc: 'SKILL.md / 按需加载技能' },
      { path: '/class27', label: '课程27 Graph 可视化与 Studio', desc: 'StateGraph / Mermaid 导出 / Studio' },
      { path: '/class28', label: '课程28 LLM 审校', desc: 'critic + reviser 顺序编排' },
      { path: '/class29', label: '课程29 航班预订客服', desc: '查询 / 改期 / 取消预订' },
      { path: '/class30', label: '课程30 A2A 服务端 / 客户端', desc: 'AgentCard / JSON-RPC / 远程调用' },
      { path: '/class31', label: '课程31 语音助手', desc: '框架事件流 / DashScope SDK' }
    ]
  }
]

const STORAGE_KEY = 'course-nav-expanded-groups'

const activeGroupId = computed(() => groups.find(g => g.courses.some(c => c.path === route.path))?.id ?? '')

const expanded = reactive<Record<string, boolean>>({})

function loadExpanded() {
  groups.forEach(g => (expanded[g.id] = false))
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]')
    if (Array.isArray(saved)) saved.forEach((id: string) => (expanded[id] = true))
  } catch {
    // 本地存储损坏时忽略，按默认状态展示
  }
  if (activeGroupId.value) expanded[activeGroupId.value] = true
}

function toggleGroup(id: string) {
  expanded[id] = !expanded[id]
  saveExpanded()
}

function saveExpanded() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(groups.filter(g => expanded[g.id]).map(g => g.id)))
}

// 切换课程时自动展开当前课程所在分组，其余分组保持用户上次的展开状态
watch(activeGroupId, id => {
  if (id && !expanded[id]) {
    expanded[id] = true
    saveExpanded()
  }
})

onMounted(loadExpanded)
</script>

<template>
  <div class="layout">
    <aside class="sidebar">
      <div class="brand">
        <h1>Spring AI Alibaba</h1>
        <p>分阶段学习演示台</p>
      </div>
      <nav class="course-nav" aria-label="课程导航">
        <section
          v-for="group in groups"
          :key="group.id"
          class="nav-group"
          :class="{ active: activeGroupId === group.id, expanded: expanded[group.id] }"
        >
          <button
            type="button"
            class="nav-group-head"
            :aria-expanded="expanded[group.id]"
            @click="toggleGroup(group.id)"
          >
            <svg class="nav-chevron" :class="{ open: expanded[group.id] }" viewBox="0 0 16 16" width="12" height="12" aria-hidden="true">
              <path d="M6 3.5 10.5 8 6 12.5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
            <span class="nav-group-title">
              <span class="nav-group-name">{{ group.title }}</span>
              <span class="nav-group-desc">{{ group.desc }}</span>
            </span>
            <span v-if="activeGroupId === group.id" class="nav-group-current">当前</span>
            <span class="nav-group-count" :title="`共 ${group.courses.length} 门课程`">{{ group.courses.length }}</span>
          </button>
          <div class="nav-group-body" :class="{ open: expanded[group.id] }" :inert="!expanded[group.id]">
            <div class="nav-group-body-inner">
              <RouterLink
                v-for="c in group.courses"
                :key="c.path"
                :to="c.path"
                class="nav-item"
                :class="{ active: route.path === c.path }"
                :aria-current="route.path === c.path ? 'page' : undefined"
              >
                <span class="nav-label">{{ c.label }}</span>
                <span class="nav-desc">{{ c.desc }}</span>
              </RouterLink>
            </div>
          </div>
        </section>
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
