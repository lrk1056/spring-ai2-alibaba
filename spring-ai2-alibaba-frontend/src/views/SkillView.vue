<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import MarkdownText from '../components/MarkdownText.vue'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet } from '../api/request'

interface SkillSummary {
  name: string
  description: string
  path: string
  source: string
}

interface SkillDetail extends SkillSummary {
  contentLength: number
  content: string
}

const skills = ref<SkillSummary[]>([])
const keyword = ref('')
const selected = ref<SkillDetail | null>(null)
const skillPrompt = ref('')
const showPrompt = ref(false)
const error = ref('')
const loadingSkills = ref(false)

const mode = ref<'skill' | 'plain'>('skill')
const question = ref('')
const messages = ref<Message[]>([])
const asking = ref(false)
let controller: AbortController | null = null

const presetQuestions = [
  '帮我 review 这段代码：public User get(String id) { return userMapper.selectById(id); }',
  '订单列表接口 limit 100000,20 很慢，怎么优化？',
  '把本周的提交记录整理成 v1.4.0 发布说明'
]

const modeHint = computed(() =>
  mode.value === 'skill'
    ? '走 /skill/chat/stream：注入技能清单，命中后模型自行调用 read_skill 读取正文，再按技能格式回答。'
    : '走 /skill/chat/plain：同一模型、同一提问，但不注入技能清单、不提供技能工具，用于对照。'
)

async function loadSkills() {
  error.value = ''
  loadingSkills.value = true
  try {
    const res = await api.skill.get('/skill/list')
    skills.value = res.data as SkillSummary[]
    if (skills.value.length && !selected.value) await openSkill(skills.value[0].name)
  } catch (e) { error.value = (e as Error).message } finally { loadingSkills.value = false }
}

async function searchSkills() {
  error.value = ''
  if (!keyword.value.trim()) { await loadSkills(); return }
  try {
    const res = await api.skill.get('/skill/search', { params: { query: keyword.value.trim() } })
    skills.value = res.data as SkillSummary[]
  } catch (e) { error.value = (e as Error).message }
}

async function openSkill(name: string) {
  error.value = ''
  try {
    const res = await api.skill.get('/skill/detail', { params: { name } })
    selected.value = res.data as SkillDetail
  } catch (e) { error.value = (e as Error).message }
}

async function loadPrompt() {
  error.value = ''
  showPrompt.value = true
  if (skillPrompt.value) return
  try {
    const res = await api.skill.get('/skill/prompt')
    skillPrompt.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data)
  } catch (e) { error.value = (e as Error).message }
}

function clearChat() {
  controller?.abort()
  controller = null
  messages.value = []
  asking.value = false
}

function stop() {
  controller?.abort()
  controller = null
  asking.value = false
}

async function send() {
  const text = question.value.trim()
  if (!text || asking.value) return
  question.value = ''
  messages.value.push({ role: 'user', content: text })
  const reply: Message = { role: 'assistant', content: '' }
  messages.value.push(reply)
  asking.value = true

  controller = new AbortController()
  try {
    if (mode.value === 'skill') {
      await streamGet(
        streamUrls.skillChat,
        { question: text },
        chunk => { reply.content += chunk },
        controller.signal
      )
    } else {
      const res = await api.skill.get('/skill/chat/plain', {
        params: { question: text },
        signal: controller.signal
      })
      reply.content = typeof res.data === 'string' ? res.data : JSON.stringify(res.data)
    }
  } catch (e) {
    if ((e as Error).name !== 'AbortError') error.value = (e as Error).message
    if (!reply.content) reply.content = '（本次调用未返回内容，请检查后端与 AI_DASHSCOPE_API_KEY 配置）'
  } finally {
    asking.value = false
    controller = null
  }
}

onMounted(loadSkills)
</script>

<template>
  <div class="view">
    <p class="tip">
      课程10 演示 Skill 技能：技能只把「名称 + 描述」放进系统提示（第一层披露），模型判断命中后才会用
      <code>read_skill</code> 读取 SKILL.md 正文（第二层），技能目录里的引用文件再由模型按需打开（第三层）。
    </p>

    <div class="skill-layout">
      <section class="card">
        <div class="card-head">
          <div>
            <h4>技能清单（清单来自 {{ skills.length }} 个 SKILL.md）</h4>
            <p class="hint">模型平时只看到这里的名称与描述，正文不占上下文。</p>
          </div>
          <button class="link-btn" :disabled="loadingSkills" @click="loadSkills">重新加载</button>
        </div>

        <div class="search-row">
          <input v-model="keyword" placeholder="按名称 / 描述检索技能，例如 sql" @keydown.enter="searchSkills" />
          <button class="btn" @click="searchSkills">检索</button>
        </div>

        <ul class="skill-list">
          <li v-for="skill in skills" :key="skill.name">
            <button class="skill-item" :class="{ active: selected?.name === skill.name }" @click="openSkill(skill.name)">
              <span class="skill-name">{{ skill.name }}</span>
              <span class="skill-desc">{{ skill.description }}</span>
            </button>
          </li>
          <li v-if="!skills.length" class="empty">
            {{ keyword.trim() ? '没有匹配的技能。' : '后端未扫描到技能：检查启动日志里的「技能目录」是否存在 SKILL.md。' }}
          </li>
        </ul>

        <div class="prompt-block">
          <button class="link-btn" @click="loadPrompt">
            {{ showPrompt ? '刷新注入的系统提示' : '查看注入系统提示的技能清单' }}
          </button>
          <pre v-if="showPrompt && skillPrompt" class="prompt-text">{{ skillPrompt }}</pre>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <div>
            <h4>SKILL.md 正文{{ selected ? `：${selected.name}` : '' }}</h4>
            <p class="hint">
              对应模型调用 <code>read_skill</code> 后拿到的内容；技能目录 {{ selected?.contentLength ?? 0 }} 字。
            </p>
          </div>
        </div>
        <article v-if="selected" class="skill-body">
          <MarkdownText :content="selected.content" />
        </article>
        <p v-else class="empty">左侧选择一个技能查看正文。</p>
        <p v-if="selected" class="skill-path">目录：<code>{{ selected.path }}</code></p>
      </section>
    </div>

    <section class="card chat-card">
      <div class="card-head">
        <div>
          <h4>技能对话</h4>
          <p class="hint">{{ modeHint }}</p>
        </div>
        <div class="mode-row">
          <button class="tab" :class="{ active: mode === 'skill' }" @click="mode = 'skill'">带技能</button>
          <button class="tab" :class="{ active: mode === 'plain' }" @click="mode = 'plain'">无技能对照</button>
          <button class="link-btn" @click="clearChat">清空对话</button>
        </div>
      </div>

      <MessageList :messages="messages" :streaming="asking">
        <template #empty>
          <div class="empty">
            试试下面的问题：命中技能时，回答会按技能里规定的结构输出；切到「无技能对照」再问一次可以对比差异。
          </div>
        </template>
      </MessageList>

      <ChatPanel
        v-model="question"
        :loading="asking"
        :preset-questions="presetQuestions"
        placeholder="例如：帮我 review 这段代码……"
        @send="send"
        @stop="stop"
      />
    </section>

    <ErrorTip :message="error" @close="error = ''" />
  </div>
</template>

<style scoped>
.skill-layout {
  display: grid;
  grid-template-columns: minmax(320px, 420px) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}
@media (max-width: 1080px) {
  .skill-layout { grid-template-columns: 1fr; }
}

.card {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 18px 20px;
  margin-bottom: 16px;
}
.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}
.card-head h4 { margin: 0 0 4px; font-size: 15px; }
.hint { margin: 0; color: #6b7280; font-size: 12px; line-height: 1.6; }
.hint code, .tip code, .skill-path code {
  background: #f3f4f6;
  border-radius: 4px;
  padding: 1px 5px;
  font-size: 12px;
}

.search-row { display: flex; gap: 8px; margin-bottom: 12px; }
.search-row input {
  flex: 1;
  min-width: 0;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  padding: 8px 10px;
  font-size: 13px;
  font-family: inherit;
}
.search-row input:focus { outline: none; border-color: #2563eb; box-shadow: 0 0 0 2px #dbeafe; }

.skill-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.skill-item {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 4px;
  text-align: left;
  padding: 10px 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
}
.skill-item:hover { border-color: #93c5fd; background: #f8fafc; }
.skill-item.active { border-color: #2563eb; background: #eff6ff; }
.skill-name { font-size: 13px; font-weight: 600; color: #111827; }
.skill-desc { font-size: 12px; color: #6b7280; line-height: 1.6; }
.empty { color: #9ca3af; font-size: 13px; padding: 8px 0; }

.prompt-block { margin-top: 14px; padding-top: 12px; border-top: 1px dashed #e5e7eb; }
.link-btn {
  border: none;
  background: none;
  color: #2563eb;
  font-size: 12px;
  cursor: pointer;
  padding: 0;
}
.link-btn:disabled { color: #9ca3af; cursor: not-allowed; }
.prompt-text {
  margin: 10px 0 0;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 12px;
  line-height: 1.7;
  background: #0f172a;
  color: #e2e8f0;
  border-radius: 8px;
  padding: 12px 14px;
}

.skill-body { max-height: 620px; overflow: auto; padding-right: 6px; }
.skill-path { margin: 12px 0 0; font-size: 12px; color: #6b7280; }

.chat-card .mode-row { margin: 0; }
</style>
