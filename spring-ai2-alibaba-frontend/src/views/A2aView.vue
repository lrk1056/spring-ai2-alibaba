<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AgentChatPanel from '../components/AgentChatPanel.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import { agentChains } from '../data/agentChains'

interface ServerInfo {
  agentName: string
  agentUrl: string
  wellKnownUrl: string
  protocol: string
  hint: string
}

type A2aTab = 'server' | 'client'

const tab = ref<A2aTab>('server')

/** 右侧调用链路随 tab 切换：服务端 / 客户端 */
const activeChain = computed(() => (tab.value === 'server' ? agentChains.class30 : agentChains.class30Client))

const info = ref<ServerInfo | null>(null)
const errorMsg = ref('')
const loading = ref(false)

async function load() {
  loading.value = true
  errorMsg.value = ''
  try {
    const res = await fetch('/api/class30/a2a-server/info')
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    info.value = await res.json()
  } catch (e) {
    errorMsg.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
        <section class="page-intro">
          <p>
            A2A（Agent-to-Agent）示例包含服务端与客户端两个角色，用 tab 切换对比：服务端把名为 <code>SaaAgent</code> 的 ReactAgent
            通过 A2A 协议对外暴露（JSON-RPC 接口 <code>/a2a</code> 与 AgentCard <code>/.well-known/agent.json</code>，端口 8110）；
            客户端通过静态配置的 <code>AgentCardProvider</code> 与 <code>A2aRemoteAgent</code> 远程调用服务端（端口 8111）。
            两个示例均关闭了 Nacos 注册发现，单机即可运行。
          </p>
        </section>

        <nav class="a2a-tabs">
          <button
            type="button"
            class="a2a-tab"
            :class="{ active: tab === 'server' }"
            @click="tab = 'server'"
          >
            <span>服务端</span>
            <span class="a2a-tab-ep">GET /a2a-server/info · :8110</span>
          </button>
          <button
            type="button"
            class="a2a-tab"
            :class="{ active: tab === 'client' }"
            @click="tab = 'client'"
          >
            <span>客户端</span>
            <span class="a2a-tab-ep">POST /a2a-client/chat · :8111</span>
          </button>
        </nav>

        <div v-show="tab === 'server'">
          <div class="agent-card">
            <div class="agent-card-head">
              <div class="agent-card-title">
                服务端状态
                <span class="agent-card-sub">先启动本服务（8110），再切到「客户端」页签（8111）</span>
              </div>
              <div class="btn-with-ep">
                <button class="btn primary" :disabled="loading" @click="load">{{ loading ? '加载中…' : '刷新服务信息' }}</button>
                <span class="btn-ep">GET /a2a-server/info</span>
              </div>
            </div>

            <p v-if="errorMsg" class="error-tip">
              <span>❌ 无法连接 A2A 服务端（8110）：{{ errorMsg }}</span>
              <button type="button" aria-label="关闭" @click="errorMsg = ''">×</button>
            </p>

            <div v-if="info" class="info-grid">
              <div class="info-item">
                <span class="k">Agent 名称</span>
                <span class="v">{{ info.agentName }}</span>
              </div>
              <div class="info-item">
                <span class="k">JSON-RPC 调用地址</span>
                <span class="v"><code>{{ info.agentUrl }}</code></span>
              </div>
              <div class="info-item">
                <span class="k">AgentCard 地址</span>
                <span class="v">
                  <a :href="info.wellKnownUrl" target="_blank" rel="noopener">{{ info.wellKnownUrl }} ↗</a>
                </span>
              </div>
              <div class="info-item">
                <span class="k">协议</span>
                <span class="v">{{ info.protocol }}</span>
              </div>
              <div class="info-item">
                <span class="k">提示</span>
                <span class="v">{{ info.hint }}</span>
              </div>
            </div>
            <p v-if="!info && !errorMsg" class="loading-tip">正在加载服务端信息…</p>
          </div>

          <div class="agent-card">
            <div class="agent-card-head">
              <div class="agent-card-title">使用方式</div>
            </div>
            <div class="usage">
              <p>
                1. 本服务启动后，AgentCard 会暴露在 <code>http://localhost:8110/.well-known/agent.json</code>，
                可直接在浏览器打开查看名称、描述、技能与调用地址。
              </p>
              <p>
                2. 启动客户端模块（8111）后，切到「客户端」页签提问，客户端会用静态 AgentCard 直连本服务的
                <code>POST /a2a</code>（JSON-RPC），把回答返回给页面。
              </p>
              <p>
                3. 如需接入 Nacos 注册中心：把 <code>spring.ai.alibaba.a2a.nacos.discovery/registry.enabled</code>
                改为 <code>true</code>，并配置 <code>NACOS_ADDRESS</code> 等环境变量。
              </p>
            </div>
          </div>
        </div>

        <div v-show="tab === 'client'">
          <p class="tip">
            使用前请先启动 A2A 服务端（<code>spring-ai-alibaba-example-agent-a2a-server</code>，端口 8110）；
            若服务端未启动，下方对话会返回「无法连接 A2A 服务端」的提示。
          </p>

          <AgentChatPanel
            base="/api/class30/client"
            chat-path="/a2a-client/chat"
            port="8111"
            intro="本页请求由 8111 转发到 8110 的 POST /a2a，可在两个服务各自的控制台观察请求日志。"
            :examples="['Spring AI Alibaba 是什么？', 'ReactAgent 怎么使用工具？']"
          />
        </div>
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="activeChain" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.a2a-tabs {
  display: inline-flex; gap: 4px; padding: 4px; margin: 0 0 10px;
  background: #e8eef7; border-radius: 10px;
}
.a2a-tab {
  display: flex; flex-direction: column; align-items: flex-start; gap: 1px;
  border: none; background: transparent; color: #4b5563;
  padding: 6px 14px; border-radius: 7px; cursor: pointer; font-size: 13px; line-height: 1.3;
}
.a2a-tab:hover { color: #1f2937; }
.a2a-tab.active {
  background: #fff; color: #1d4ed8; font-weight: 600;
  box-shadow: 0 1px 3px rgba(15, 23, 42, .12);
}
.a2a-tab-ep { font-size: 10px; opacity: .7; font-weight: 400; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }

.info-grid { display: flex; flex-direction: column; gap: 8px; }
.info-item { display: flex; gap: 12px; font-size: 13px; line-height: 1.6; }
.info-item .k { flex: 0 0 130px; color: #6b7280; }
.info-item .v { flex: 1; word-break: break-all; color: #111827; }
.info-item code { background: #f3f4f6; padding: 1px 5px; border-radius: 4px; font-size: 12px; }
.info-item a { color: #2563eb; }
.loading-tip { color: #9ca3af; font-size: 12px; margin: 0; }
.usage p { margin: 0 0 8px; font-size: 13px; color: #4b5563; line-height: 1.75; }
.usage p:last-child { margin-bottom: 0; }
.usage code { background: #f3f4f6; padding: 1px 5px; border-radius: 4px; font-size: 12px; }
.tip { font-size: 12px; color: #6b7280; line-height: 1.7; margin: 0 0 10px; }
.tip code { background: #eff6ff; padding: 1px 5px; border-radius: 4px; font-size: 12px; }
</style>
