<script setup lang="ts">
import { ref } from 'vue'
import EndpointTag from '../components/EndpointTag.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import { agentChains } from '../data/agentChains'

interface AuditorResponse {
  originalAnswer: string | null
  critic: string | null
  revised: string | null
  success: boolean
  error: string | null
}

const question = ref('谁是美国第一任总统？')
const answer = ref('乔治·华盛顿是美国第一任总统，他于 1789 年成为美国首任总统。')
const loading = ref(false)
const result = ref<AuditorResponse | null>(null)
const errorMsg = ref('')

async function audit() {
  if (!question.value.trim() || loading.value) return
  loading.value = true
  result.value = null
  errorMsg.value = ''
  try {
    const res = await fetch('/api/class28/auditor/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ question: question.value, answer: answer.value })
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data: AuditorResponse = await res.json()
    result.value = data
    if (!data.success) errorMsg.value = data.error || '审校失败'
  } catch (e) {
    errorMsg.value = (e as Error).message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
    <section class="page-intro">
      <p>
        多 Agent 顺序编排（SequentialAgent）：先由 <code>critic_agent</code> 拆解并逐条核验答案中的事实主张
        （可调用 <code>web_search</code> 联网搜索，未配置 <code>TAVILY_API_KEY</code> 时自动降级为不联网核验并注明），
        再由 <code>reviser_agent</code> 按核查发现做最小化修订。<code>CriticAgentHook</code> / <code>ReviserAgentHook</code>
        负责在模型输出后记录日志、清除 <code>---END-OF-EDIT---</code> 结束标记。
      </p>
    </section>

    <div class="agent-card">
      <div class="agent-card-head">
        <div class="agent-card-title">
          审校输入
          <span class="agent-card-sub">提供问题 + 待审校的答案，answer 可留空</span>
        </div>
        <EndpointTag method="POST" path="/auditor/chat" port="8108" proxy="/api/class28/auditor/chat" desc="触发 critic_agent → reviser_agent 流水线" />
      </div>
      <div class="auditor-form">
        <label>问题</label>
        <input v-model="question" type="text" placeholder="输入问题，例如：谁是美国第一任总统？" />
        <label>待审校的答案</label>
        <textarea v-model="answer" rows="4" placeholder="输入需要核查与修订的答案"></textarea>
        <div class="action-row">
          <div class="btn-with-ep">
            <button class="btn primary" :disabled="loading || !question.trim()" @click="audit">
              {{ loading ? '审校中…' : '开始审校' }}
            </button>
            <span class="btn-ep">POST /auditor/chat</span>
          </div>
        </div>
      </div>
    </div>

    <p v-if="errorMsg" class="error-tip">
      <span>❌ {{ errorMsg }}</span>
      <button type="button" aria-label="关闭" @click="errorMsg = ''">×</button>
    </p>

    <div v-if="result" class="result-grid">
      <div class="agent-card result-card">
        <div class="agent-card-head">
          <div class="agent-card-title">原始答案</div>
        </div>
        <pre>{{ result.originalAnswer || '（未提供）' }}</pre>
      </div>
      <div class="agent-card result-card critic">
        <div class="agent-card-head">
          <div class="agent-card-title">critic_agent 核查发现</div>
        </div>
        <pre>{{ result.critic || '（无输出）' }}</pre>
      </div>
      <div class="agent-card result-card revised">
        <div class="agent-card-head">
          <div class="agent-card-title">reviser_agent 修订后答案</div>
        </div>
        <pre>{{ result.revised || '（无输出）' }}</pre>
      </div>
    </div>
  
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class28" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.auditor-form { display: flex; flex-direction: column; gap: 6px; }
.auditor-form label { font-size: 12px; color: #6b7280; margin-top: 4px; }
.auditor-form input, .auditor-form textarea {
  border: 1px solid #d1d5db; border-radius: 6px; padding: 9px 10px;
  font-size: 13px; font-family: inherit; width: 100%;
}
.auditor-form textarea { resize: vertical; }
.auditor-form .action-row { margin-top: 8px; }
.result-grid { display: grid; grid-template-columns: 1fr; gap: 12px; }
.result-card { margin-bottom: 0; }
.result-card pre {
  margin: 0; white-space: pre-wrap; word-break: break-word;
  font-family: inherit; font-size: 13px; line-height: 1.7; color: #1f2937;
}
.result-card.critic { border-color: #fde68a; background: #fffbeb; }
.result-card.revised { border-color: #bbf7d0; background: #f0fdf4; }
</style>
