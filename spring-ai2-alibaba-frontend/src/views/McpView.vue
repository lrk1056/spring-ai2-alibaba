<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import ChatPanel from '../components/ChatPanel.vue'
import MessageList, { type Message } from '../components/MessageList.vue'
import type { ApiMode } from '../components/apiMode'
import ErrorTip from '../components/ErrorTip.vue'
import { api, streamUrls } from '../api/courses'
import { streamGet } from '../api/request'

const question = ref('北京天气怎么样')
const sessionId = ref('demo-session')
const userId = ref('demo-user')
const messages = ref<Message[]>([])
const loading = ref(false)
const error = ref('')
const status = ref('检查中...')
const mode = ref('chatStream')

type GroupKey = 'client' | 'invoke' | 'server'

type McpMode = ApiMode & {
  title: string
  group: GroupKey
  base: 'mcpClient' | 'mcpInvoke' | 'mcpServer'
  path: string
  stream?: boolean
  url?: string
  question?: boolean
  preset?: string
  /** POST 时把输入框内容作为 JSON body 发送 */
  method?: 'GET' | 'POST' | 'DELETE'
  body?: boolean
  /** GET 时把输入框内容作为该查询参数发送 */
  param?: string
  /** 会话记忆类接口：结果以 Markdown 直接写入对话区 */
  memory?: 'history' | 'sessions' | 'clear'
}

const modes: McpMode[] = [
  // ---- Client 工程（8089）：调用链、降级与协议能力 ----
  { key: 'chatStream', title: '自动选择对话 · 流式', group: 'client', label: 'GET /client/chat/stream', desc: '先探测 MCP，可用则用 MCP 工具；Flux 流式输出，MCP 流出错时自动切到本地流式。', base: 'mcpClient', path: '/client/chat/stream', stream: true, url: streamUrls.mcpChat, question: true },
  { key: 'chat', title: '自动选择对话（MCP 优先）', group: 'client', label: 'GET /client/chat', desc: '先探测 MCP，可用则用 MCP 工具；探测失败或调用异常立即降级到本地工具。', base: 'mcpClient', path: '/client/chat', question: true },
  { key: 'chatOnly', title: '仅 MCP 对话（不降级）', group: 'client', label: 'GET /client/chat/mcp-only', desc: '强制走 MCP，失败返回可读说明而不降级，用于观察 Server 未启动时的行为。', base: 'mcpClient', path: '/client/chat/mcp-only', question: true },
  { key: 'chatOnlyStream', title: '仅 MCP 对话 · 流式', group: 'client', label: 'GET /client/chat/mcp-only/stream', desc: '强制走 MCP 的 Flux 版本；不可达时以文本分片说明原因。', base: 'mcpClient', path: '/client/chat/mcp-only/stream', stream: true, url: streamUrls.mcpChatOnly, question: true },
  { key: 'clientStatus', title: '连接状态观测', group: 'client', label: 'GET /client/status', desc: '返回 MCP 开关、客户端数、初始化数、工具数、冷却剩余时间与当前生效策略。', base: 'mcpClient', path: '/client/status' },
  { key: 'clientTools', title: 'Client 工具清单', group: 'client', label: 'GET /client/tools', desc: '经 MCP 协议 listTools 取回 Server 的工具名、描述与入参 schema（首次会触发握手）。', base: 'mcpClient', path: '/client/tools' },
  { key: 'clientCallTool', title: 'Client 调用 queryOrder', group: 'client', label: 'POST /client/tools/{name}', desc: '通过 MCP 协议直接调用工具名 queryOrder，输入框为参数 JSON；不经过模型。', base: 'mcpClient', path: '/client/tools/queryOrder', method: 'POST', body: true, preset: '{"orderNo":"ORDER-1001"}' },
  { key: 'clientResources', title: 'Client 资源清单', group: 'client', label: 'GET /client/resources', desc: '经 listResources 取回 Server 注册的资源 URI、名称、描述与 MIME 类型。', base: 'mcpClient', path: '/client/resources' },
  { key: 'clientReadResource', title: 'Client 读取 app-info 资源', group: 'client', label: 'GET /client/resources/read', desc: '按资源 URI 读取内容，输入框填 URI，默认 course://app-info。', base: 'mcpClient', path: '/client/resources/read', param: 'uri', preset: 'course://app-info' },
  { key: 'clientPrompts', title: 'Client 提示词清单', group: 'client', label: 'GET /client/prompts', desc: '经 listPrompts 取回 Server 预置提示词模板及其参数定义。', base: 'mcpClient', path: '/client/prompts' },
  { key: 'clientGetPrompt', title: 'Client 渲染 weather-brief', group: 'client', label: 'POST /client/prompts/{name}', desc: '按名称渲染提示词并返回消息列表，输入框为参数 JSON，默认 {"city":"北京"}。', base: 'mcpClient', path: '/client/prompts/weather-brief', method: 'POST', body: true, preset: '{"city":"北京"}' },

  // ---- Server 工程（8088）：对端能力直读与存活探针 ----
  { key: 'capTools', title: 'Server 工具清单', group: 'server', label: 'GET /server/tools', desc: '直读 Server 注册表，列出全部工具、描述与入参 schema。', base: 'mcpServer', path: '/server/tools' },
  { key: 'capCallTool', title: 'Server 调用 queryOrder', group: 'server', label: 'POST /server/tools/{name}', desc: '用反射直接执行 @McpTool 方法，输入框为该工具的参数 JSON。', base: 'mcpServer', path: '/server/tools/queryOrder', method: 'POST', body: true, preset: '{"orderNo":"ORDER-1001"}' },
  { key: 'capResources', title: 'Server 资源清单', group: 'server', label: 'GET /server/resources', desc: '列出 Server 注册的 MCP 资源（如 course://app-info）。', base: 'mcpServer', path: '/server/resources' },
  { key: 'capReadResource', title: 'Server 读取 app-info 资源', group: 'server', label: 'GET /server/resources/read', desc: '按 URI 读取资源正文，输入框填 URI，默认 course://app-info。', base: 'mcpServer', path: '/server/resources/read', param: 'uri', preset: 'course://app-info' },
  { key: 'capPrompts', title: 'Server 提示词清单', group: 'server', label: 'GET /server/prompts', desc: '列出 Server 预置提示词模板及其参数。', base: 'mcpServer', path: '/server/prompts' },
  { key: 'capGetPrompt', title: 'Server 渲染 weather-brief', group: 'server', label: 'POST /server/prompts/{name}', desc: '渲染提示词模板并返回消息列表，输入框为参数 JSON，默认 {"city":"北京"}。', base: 'mcpServer', path: '/server/prompts/weather-brief', method: 'POST', body: true, preset: '{"city":"北京"}' },
  { key: 'health', title: 'Server 存活探针', group: 'server', label: 'GET /mcp/health', desc: 'Server 工程健康检查，返回 status=UP。', base: 'mcpServer', path: '/mcp/health' },

  // ---- Invoke 工程（8090）：本地/外部 MCP 流式调用 + MySQL 会话记忆 ----
  { key: 'tools', title: '已连接 MCP 工具清单', group: 'invoke', label: 'GET /mcp/tools', desc: '按连接分组列出工具名；带 30 秒超时保护，避免惰性握手卡住请求。', base: 'mcpInvoke', path: '/mcp/tools' },
  { key: 'localStream', title: '本地 @Tool 对话 · 流式', group: 'invoke', label: 'GET /mcp/local/stream', desc: '不使用 MCP，直接调用本地 @Tool（getWeatherLocal）的 Flux 版本，作为对照基线。', base: 'mcpInvoke', path: '/mcp/local/stream', stream: true, url: streamUrls.mcpLocal, question: true, preset: '北京天气怎么样' },
  { key: 'stdioStream', title: 'stdio MCP 对话 · 流式', group: 'invoke', label: 'GET /mcp/stdio/stream', desc: '通过 stdio 子进程启动的 MCP 服务（12306 火车票/车站查询），Flux 输出。', base: 'mcpInvoke', path: '/mcp/stdio/stream', stream: true, url: streamUrls.mcpStdio, question: true, preset: '北京到天津的高铁票有哪些' },
  { key: 'sseStream', title: '外部 SSE MCP 对话 · 流式', group: 'invoke', label: 'GET /mcp/sse/stream', desc: '外部 SSE 传输的 MCP 服务（12306），Flux 输出。', base: 'mcpInvoke', path: '/mcp/sse/stream', stream: true, url: streamUrls.mcpSse, question: true, preset: '北京到天津的高铁票有哪些' },
  { key: 'streamableStream', title: '外部 StreamHTTP MCP 对话 · 流式', group: 'invoke', label: 'GET /mcp/streamable/stream', desc: '外部 Streamable HTTP 传输的 MCP 服务（必应中文搜索），Flux 输出。', base: 'mcpInvoke', path: '/mcp/streamable/stream', stream: true, url: streamUrls.mcpStreamable, question: true, preset: '用必应搜索北京到天津的高铁票有哪些' },
  { key: 'memoryHistory', title: '会话活动视图（查历史）', group: 'invoke', label: 'GET /mcp/memory/history', desc: '按 sessionId 读取模型实际看到的历史消息，结果以列表写入对话区。', base: 'mcpInvoke', path: '/mcp/memory/history', memory: 'history' },
  { key: 'memorySessions', title: '用户会话列表', group: 'invoke', label: 'GET /mcp/memory/sessions', desc: '按 userId 列出 MySQL 中的会话，结果以列表写入对话区。', base: 'mcpInvoke', path: '/mcp/memory/sessions', memory: 'sessions' },
  { key: 'memoryClear', title: '清空会话记忆', group: 'invoke', label: 'DELETE /mcp/memory/clear', desc: '按 sessionId 级联删除会话事件与索引；破坏性操作，结果写入对话区。', base: 'mcpInvoke', path: '/mcp/memory/clear', memory: 'clear' }
]

const groups: { key: GroupKey; title: string; desc: string }[] = [
  { key: 'client', title: 'MCP Client', desc: '8089：自动选择/强制 MCP、流式降级，以及协议层工具/资源/提示词。' },
  { key: 'server', title: 'MCP Server', desc: '8088：对端注册表的工具、资源、提示词与存活探针。' },
  { key: 'invoke', title: 'MCP Invoke', desc: '8090：本地 @Tool、stdio 与外部 SSE/StreamHTTP，以及 MySQL 会话记忆。' }
]

function groupModes(group: GroupKey) {
  return modes.filter((item) => item.group === group)
}

const activeGroup = ref<GroupKey>('client')
const activeModes = computed(() => groupModes(activeGroup.value))
const activeGroupInfo = computed(() => groups.find((item) => item.key === activeGroup.value)!)

const current = () => modes.find((item) => item.key === mode.value)!
const statusError = computed(() => /未启动|failed|error/i.test(status.value))

/** 会话记忆三个接口：结果直接渲染成 Markdown 进对话区，不再单独占一块面板 */
async function runMemory(action: 'history' | 'sessions' | 'clear'): Promise<string> {
  if (action === 'history') {
    const res = await api.mcpInvoke.get('/mcp/memory/history', { params: { sessionId: sessionId.value } })
    const rows = Array.isArray(res.data) ? (res.data as { role?: string; content?: string }[]) : []
    if (!rows.length) return `sessionId \`${sessionId.value}\` 下暂无历史消息。`
    const items = rows.map((item, index) => `${index + 1}. **${item.role || 'unknown'}**：${item.content || ''}`)
    return [`**历史消息** · sessionId \`${sessionId.value}\` · 共 ${rows.length} 条`, '', ...items].join('\n')
  }
  if (action === 'sessions') {
    const res = await api.mcpInvoke.get('/mcp/memory/sessions', { params: { userId: userId.value } })
    const rows = Array.isArray(res.data) ? (res.data as { id: string; createdAt: string }[]) : []
    if (!rows.length) return `userId \`${userId.value}\` 下暂无会话。`
    const items = rows.map((item) => `- \`${item.id}\` · ${item.createdAt}`)
    return [`**用户会话** · userId \`${userId.value}\` · 共 ${rows.length} 个`, '', ...items].join('\n')
  }
  const res = await api.mcpInvoke.delete('/mcp/memory/clear', { params: { sessionId: sessionId.value } })
  return `**清空会话记忆** · sessionId \`${sessionId.value}\`\n\n${String(res.data)}`
}

async function refreshStatus() {
  try {
    const res = await api.mcpClient.get('/client/status')
    status.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data)
  } catch (e) {
    status.value = `Client 未启动（${(e as Error).message}）`
  }
}
onMounted(refreshStatus)

function pick(key: string) {
  mode.value = key
  const selected = current()
  activeGroup.value = selected.group
  if (selected.preset) question.value = selected.preset
}

/** 切换分组：默认选中该组第一个接口 */
function switchGroup(group: GroupKey) {
  if (group === activeGroup.value) return
  pick(groupModes(group)[0].key)
}

/** 需要入参的接口才展示输入框；无参接口（状态、清单类）只给一个「执行」按钮 */
const needsInput = computed(() => {
  const selected = current()
  return !!(selected.question || selected.body || selected.param)
})

/** 输入框提示语随接口类型变化 */
const inputPlaceholder = computed(() => {
  const selected = current()
  if (selected.memory) return `无需输入，使用上方 sessionId / userId 后直接发送`
  if (selected.body) return '输入 JSON 参数，例如 {"orderNo":"ORDER-1001"}'
  if (selected.param) return '输入资源 URI，例如 course://app-info'
  if (selected.question) return '输入问题，例如：北京天气怎么样'
  return '该接口无需输入，直接点击发送'
})

async function send() {
  if (loading.value) return
  const selected = current()
  if ((selected.question || selected.body || selected.param) && !question.value.trim()) return
  error.value = ''
  loading.value = true
  const input = selected.question || selected.body || selected.param ? ` ${question.value}` : ''
  messages.value.push({ role: 'user', content: `[${selected.label}]${input}` })
  try {
    if (selected.memory) {
      messages.value.push({ role: 'assistant', content: await runMemory(selected.memory) })
      return
    }
    if (selected.stream) {
      messages.value.push({ role: 'assistant', content: '' })
      const target = messages.value[messages.value.length - 1]
      await streamGet(selected.url!, { question: question.value, sessionId: sessionId.value, userId: userId.value }, (chunk) => {
        target.content += chunk
      })
    } else if (selected.method === 'POST') {
      let payload: unknown = {}
      if (selected.body) {
        try {
          payload = JSON.parse(question.value)
        } catch {
          throw new Error('入参不是合法 JSON，请检查输入框内容')
        }
      }
      const res = await api[selected.base].post(selected.path, payload)
      messages.value.push({ role: 'assistant', content: typeof res.data === 'string' ? res.data : JSON.stringify(res.data, null, 2) })
    } else {
      const params = selected.param
        ? { [selected.param]: question.value }
        : selected.question
          ? { question: question.value, sessionId: sessionId.value, userId: userId.value }
          : undefined
      const res = await api[selected.base].get(selected.path, params ? { params } : undefined)
      messages.value.push({ role: 'assistant', content: typeof res.data === 'string' ? res.data : JSON.stringify(res.data, null, 2) })
    }
  } catch (e) {
    error.value = (e as Error).message
    messages.value.push({ role: 'assistant', content: '（请求失败，请确认对应工程已启动）' })
  } finally {
    loading.value = false
    refreshStatus()
  }
}
</script>

<template>
  <div class="view mcp-view">
    <p class="tip">课程8 演示 MCP 的工具、资源、提示词三类能力，以及本地/外部调用与 Server 未启动时的降级。右侧 {{ modes.length }} 个接口按工程分 3 组，Tab 切换查看；会话记忆接口在 Invoke 组内，结果直接显示在对话区。</p>
    <div class="status-line">
      <span class="status-dot" :class="{ error: statusError }"></span>
      <span class="status-label">MCP 状态</span>
      <code>{{ status }}</code>
      <button class="btn small" @click="refreshStatus">刷新</button>
    </div>
    <div class="mcp-layout">
      <div class="mcp-main">
        <MessageList :messages="messages">
          <template #empty>
            <div class="mcp-empty">
              <svg width="46" height="46" viewBox="0 0 24 24" fill="none" stroke="#cbd5e1" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
                <path d="M21 11.5a8.4 8.4 0 0 1-8.5 8.3 8.6 8.6 0 0 1-3.8-.9L3 21l2.1-5.3a8.2 8.2 0 0 1-1-3.9A8.4 8.4 0 0 1 12.5 3 8.4 8.4 0 0 1 21 11.5Z" />
                <path d="M8.5 10.5h7M8.5 13.5h4.5" />
              </svg>
              <h3>开始一次 MCP 对话</h3>
              <p>在右侧选择一个接口：无参接口直接点「执行」，<br />带对话或参数的接口在下方输入后点「发送」。</p>
            </div>
          </template>
        </MessageList>
        <div v-if="current().question || current().memory" class="param-row">
          <label>sessionId
            <input v-model="sessionId" placeholder="demo-session" />
          </label>
          <label>userId
            <input v-model="userId" placeholder="demo-user" />
          </label>
          <span class="param-tip">聊天请求统一携带 sessionId / userId；Invoke 工程会按 sessionId 写入 MySQL 会话</span>
        </div>
        <ChatPanel v-if="needsInput" v-model="question" :placeholder="inputPlaceholder" :loading="loading" @send="send" />
        <div v-else class="action-row">
          <span class="action-hint">
            {{ current().memory ? '该接口无请求体，使用上方 sessionId / userId 后直接执行' : '该接口无入参，点击直接发起请求' }}
          </span>
          <button class="btn primary" :disabled="loading" @click="send">
            {{ loading ? '请求中…' : `执行 ${current().label}` }}
          </button>
        </div>
        <ErrorTip :message="error" @close="error = ''" />
      </div>

      <aside class="mcp-side">
        <div class="side-head">
          <div class="side-title">
            <strong>接口分组</strong>
            <span class="side-count">{{ modes.length }}</span>
          </div>
          <span class="side-tip">{{ groups.length }} 个工程 · Tab 切换</span>
        </div>

        <div class="group-tabs" role="tablist" aria-label="接口分组">
          <button
            v-for="group in groups"
            :key="group.key"
            type="button"
            role="tab"
            class="group-tab"
            :class="{ active: activeGroup === group.key }"
            :aria-selected="activeGroup === group.key"
            @click="switchGroup(group.key)"
          >
            <span class="tab-title">{{ group.title }}</span>
            <span class="tab-count">{{ groupModes(group.key).length }}</span>
          </button>
        </div>
        <p class="group-desc">{{ activeGroupInfo.desc }}</p>

        <div class="api-groups">
          <div class="api-grid">
            <button
              v-for="item in activeModes"
              :key="item.key"
              type="button"
              class="api-btn"
              :class="{ active: item.key === mode }"
              @click="pick(item.key)"
            >
              <span class="api-title">{{ item.title }}</span>
              <span class="api-path">{{ item.label }}</span>
              <span class="api-desc">{{ item.desc }}</span>
            </button>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
/* 本页占满内容区宽度：聊天区保持原有宽度，接口分组贴到右侧留白处 */
.mcp-view { max-width: none; }

/* 顶部说明与状态改为轻量文本，避免与下方卡片抢视线 */
.tip {
  margin: 0 0 10px; padding: 0 2px;
  background: transparent; border: 0;
  font-size: 12.5px; color: #94a3b8;
}

.status-line {
  display: flex; align-items: center; gap: 8px;
  padding: 0 2px; margin-bottom: 12px;
  font-size: 12px; color: #64748b;
}
.status-dot {
  width: 7px; height: 7px; border-radius: 50%;
  background: #22c55e; box-shadow: 0 0 0 3px #dcfce7;
  flex: none;
}
.status-dot.error { background: #f59e0b; box-shadow: 0 0 0 3px #fef3c7; }
.status-label { color: #94a3b8; }
.status-line code {
  color: #334155; font-size: 12px; font-weight: 500;
  max-width: 70%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.status-line .btn { margin-left: 2px; }

.mcp-layout {
  display: grid;
  /* 面板宽度随窗口自适应（340~420px），两栏始终相邻，避免宽屏下被拉开 */
  grid-template-columns: minmax(0, 1fr) clamp(380px, 26vw, 520px);
  gap: 18px;
  align-items: start;
}
.mcp-main { min-width: 0; }

/* 消息区：留白更舒展，气泡限制阅读宽度 */
:deep(.message-list) { padding: 22px 26px; }
:deep(.message .bubble) { max-width: 820px; }

.mcp-empty {
  margin: auto; padding: 24px;
  display: flex; flex-direction: column; align-items: center; gap: 6px;
  text-align: center;
}
.mcp-empty h3 { margin: 6px 0 0; font-size: 15px; font-weight: 600; color: #475569; }
.mcp-empty p { margin: 0; font-size: 12.5px; color: #94a3b8; line-height: 1.8; }

/* 右侧接口面板：一张卡承载全部内容，组间用分隔线而不是层层嵌套卡片 */
.mcp-side {
  position: sticky; top: 8px;
  display: flex; flex-direction: column;
  max-height: calc(100vh - 150px);
  padding: 14px 14px 8px;
  background: #fff; border: 1px solid #e5e7eb; border-radius: 12px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, .05);
}
.side-head {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  padding: 0 2px 10px; border-bottom: 1px solid #f1f3f5;
}
.side-title { display: flex; align-items: center; gap: 8px; }
.side-title strong { font-size: 14px; color: #111827; }
.side-count {
  min-width: 20px; text-align: center;
  font-size: 11px; color: #2563eb; background: #eff6ff;
  border-radius: 999px; padding: 1px 7px;
}
.side-tip { font-size: 11px; color: #9ca3af; }

.api-groups {
  flex: 1 1 auto; min-height: 0;
  overflow-y: auto;
  padding: 2px 4px 6px 2px; margin-top: 6px;
}
.api-groups::-webkit-scrollbar { width: 6px; }
.api-groups::-webkit-scrollbar-thumb { background: #dbe1e8; border-radius: 3px; }
.api-groups::-webkit-scrollbar-track { background: transparent; }

/* 分组改为 Tab：一次只渲染一个工程的接口，避免三组长列表堆在一起 */
.group-tabs {
  display: flex; gap: 4px; margin-top: 10px;
  padding: 3px; background: #f1f5f9; border-radius: 9px;
}
.group-tab {
  flex: 1 1 0; min-width: 0;
  display: flex; align-items: center; justify-content: center; gap: 5px;
  padding: 6px 4px; cursor: pointer;
  background: transparent; border: 0; border-radius: 7px;
  font-size: 12px; font-weight: 500; color: #64748b;
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
  transition: background .12s, color .12s, box-shadow .12s;
}
.group-tab:hover { color: #334155; }
.group-tab.active {
  background: #fff; color: #1d4ed8; font-weight: 600;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .08);
}
.tab-count {
  min-width: 16px; text-align: center;
  font-size: 10.5px; font-weight: 400; color: #94a3b8;
  background: #e2e8f0; border-radius: 999px; padding: 0 5px;
}
.group-tab.active .tab-count { color: #2563eb; background: #eff6ff; }
.group-desc {
  margin: 8px 2px 0; font-size: 11px; line-height: 1.6; color: #94a3b8;
}

.api-grid { display: grid; gap: 2px; grid-template-columns: 1fr; }
.api-btn {
  display: flex; flex-direction: column; align-items: flex-start; gap: 1px;
  padding: 6px 10px 7px; text-align: left; cursor: pointer;
  background: transparent; border: 1px solid transparent; border-radius: 8px;
  box-shadow: inset 2px 0 0 transparent;
  transition: background .12s, border-color .12s;
}
.api-btn:hover { background: #f8fafc; }
.api-btn.active {
  background: #eff6ff; border-color: #dbeafe;
  box-shadow: inset 2px 0 0 #2563eb;
}
.api-title { font-size: 12.5px; font-weight: 500; color: #334155; line-height: 1.35; }
.api-btn.active .api-title { color: #1d4ed8; font-weight: 600; }
.api-path {
  font-size: 10.5px; color: #94a3b8; line-height: 1.4;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  word-break: break-all;
}
.api-btn.active .api-path { color: #3b82f6; }
.api-desc {
  margin-top: 1px; font-size: 10.5px; color: #94a3b8; line-height: 1.5;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical;
  overflow: hidden;
}

.param-row { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin: 0 0 8px; }
.param-row label { display: flex; align-items: center; gap: 6px; font-size: 12px; color: #64748b; }
.param-row input {
  width: 140px; padding: 5px 8px; font-size: 12px; color: #334155;
  border: 1px solid #e2e8f0; border-radius: 6px; background: #fff;
}
.param-row input:focus { outline: none; border-color: #93c5fd; box-shadow: 0 0 0 2px #dbeafe; }
.param-tip { font-size: 11px; color: #94a3b8; }

/* 无参接口：不渲染空输入框，只保留一个执行按钮，交互与清单类接口一致 */
.action-row {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 12px 14px; margin-top: 8px;
  background: #f8fafc; border: 1px dashed #e2e8f0; border-radius: 10px;
}
.action-hint { font-size: 12px; color: #94a3b8; }
.action-row .btn { flex: none; }

@media (max-width: 1100px) {
  .mcp-layout { grid-template-columns: 1fr; }
  .mcp-side { position: static; order: -1; max-height: none; }
  .api-groups { overflow: visible; }
  .status-line code { max-width: 100%; }
}
</style>
