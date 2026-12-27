<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AgentChatPanel from '../components/AgentChatPanel.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import { agentChains } from '../data/agentChains'

interface SkillItem {
  name: string
  description: string
}

const skills = ref<SkillItem[]>([])
const loadError = ref('')
const loading = ref(false)

async function loadSkills() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await fetch('/api/class26/skills/list')
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    skills.value = await res.json()
  } catch (e) {
    loadError.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

onMounted(loadSkills)
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
    <section class="page-intro">
      <p>
        技能（Skills）采用「渐进式披露」：技能定义放在模块根目录 <code>skills/&lt;技能名&gt;/SKILL.md</code>，
        其 <code>name</code> / <code>description</code> 作为清单注入系统提示；
        <code>SkillsInterceptor(onDemand=true)</code> 在模型判断需要时再提供 <code>read_skill</code> 工具读取完整步骤，
        避免一次性塞入大量上下文。新增技能只需新建目录与 SKILL.md，无需改代码。
      </p>
    </section>

    <div class="agent-card">
      <div class="agent-card-head">
        <div class="agent-card-title">
          已加载技能
          <span class="agent-card-sub">修改 skills/ 下的 SKILL.md 后点击刷新即可生效</span>
        </div>
        <div class="btn-with-ep">
          <button class="btn" :disabled="loading" @click="loadSkills">{{ loading ? '加载中…' : '刷新技能清单' }}</button>
          <span class="btn-ep">GET /skills/list</span>
        </div>
      </div>
      <div class="skill-row">
        <span v-if="loadError" class="skill-error">加载失败：{{ loadError }}</span>
        <span v-for="s in skills" :key="s.name" class="skill-chip" :title="s.description">
          <strong>{{ s.name }}</strong>
          <span>{{ s.description }}</span>
        </span>
        <span v-if="!skills.length && !loadError" class="skill-empty">（未加载到技能，请确认模块根目录 skills/ 下存在 SKILL.md）</span>
      </div>
    </div>

    <AgentChatPanel
      base="/api/class26"
      chat-path="/skills/chat"
      port="8106"
      intro="请求匹配某个技能时，Agent 会先读取对应 SKILL.md，再按其中的步骤完成任务。"
      :examples="['请评审这段代码：public int div(int a,int b){return a/b;}', '分析这条 SQL 的优化点：SELECT * FROM orders WHERE YEAR(created_at)=2024']"
    />
  
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class26" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.skill-row { display: flex; flex-wrap: wrap; gap: 8px; align-items: stretch; }
.skill-chip {
  display: inline-flex; flex-direction: column; gap: 2px;
  padding: 6px 10px; border-radius: 8px; background: #eff6ff; border: 1px solid #bfdbfe;
  font-size: 12px; color: #1e3a8a; max-width: 420px;
}
.skill-chip span { color: #64748b; font-size: 11px; line-height: 1.5; }
.skill-empty { font-size: 12px; color: #9ca3af; }
.skill-error { font-size: 12px; color: #dc2626; }
</style>
