<script setup lang="ts">
import { computed, ref } from 'vue'
import VoiceAssistantPanel from '../components/VoiceAssistantPanel.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import { agentChains } from '../data/agentChains'

type VoiceTab = 'framework' | 'sdk'

const tab = ref<VoiceTab>('framework')

/** 右侧调用链路随 tab 切换：框架事件流版 / DashScope SDK 版 */
const activeChain = computed(() => (tab.value === 'framework' ? agentChains.class31 : agentChains.class31Sdk))
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
        <section class="page-intro">
          <p>
            语音助手（课程31）：同一语音场景提供两套实现，用 tab 切换对比——框架事件流版使用 Spring AI Alibaba DashScope starter 自动装配的
            <code>TranscriptionModel</code>（fun-asr-realtime）与 <code>TextToSpeechModel</code>（qwen-audio-3.1-tts-flash）；
            DashScope SDK 版直接调用 <code>dashscope-sdk-java</code> 的 <code>Recognition</code>（fun-asr-realtime）与
            <code>SpeechSynthesizer</code>（cosyvoice-v3-flash）。两者共用同一个 ReactAgent 作为航空公司语音客服
            （查询预订 <code>0001</code> / <code>0002</code>、修改航班日期）和同一套事件流协议。
          </p>
        </section>

        <nav class="voice-tabs">
          <button
            type="button"
            class="voice-tab"
            :class="{ active: tab === 'framework' }"
            @click="tab = 'framework'"
          >
            <span>框架事件流版</span>
            <span class="voice-tab-ep">WS /ws/voice/framework</span>
          </button>
          <button
            type="button"
            class="voice-tab"
            :class="{ active: tab === 'sdk' }"
            @click="tab = 'sdk'"
          >
            <span>DashScope SDK 版</span>
            <span class="voice-tab-ep">WS /ws/voice/sdk</span>
          </button>
        </nav>

        <VoiceAssistantPanel
          v-show="tab === 'framework'"
          base="/api/class31"
          mode="framework"
          ws-path="/ws/voice/framework"
          port="8112"
          intro="框架事件流版：TranscriptionModel（fun-asr-realtime）+ TextToSpeechModel（qwen-audio-3.1-tts-flash）。点击「连接 WebSocket」后可发送文字或录音（浏览器重采样为 PCM 16k），助手用语音回复并在下方日志展示完整事件流。"
        />

        <VoiceAssistantPanel
          v-show="tab === 'sdk'"
          base="/api/class31"
          mode="sdk"
          ws-path="/ws/voice/sdk"
          port="8112"
          intro="DashScope SDK 版：直接调用 dashscope-sdk-java 的 Recognition（fun-asr-realtime）与 SpeechSynthesizer（cosyvoice-v3-flash）。操作方式与框架版一致，便于对比两种接入方式的差异。"
        />
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="activeChain" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.voice-tabs {
  display: inline-flex; gap: 4px; padding: 4px; margin: 0 0 10px;
  background: #e8eef7; border-radius: 10px;
}
.voice-tab {
  display: flex; flex-direction: column; align-items: flex-start; gap: 1px;
  border: none; background: transparent; color: #4b5563;
  padding: 6px 14px; border-radius: 7px; cursor: pointer; font-size: 13px; line-height: 1.3;
}
.voice-tab:hover { color: #1f2937; }
.voice-tab.active {
  background: #fff; color: #1d4ed8; font-weight: 600;
  box-shadow: 0 1px 3px rgba(15, 23, 42, .12);
}
.voice-tab-ep { font-size: 10px; opacity: .7; font-weight: 400; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
</style>
