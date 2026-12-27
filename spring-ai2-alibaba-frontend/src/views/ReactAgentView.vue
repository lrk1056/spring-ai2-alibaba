<script setup lang="ts">
import AgentChatPanel from '../components/AgentChatPanel.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import { agentChains } from '../data/agentChains'
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
    <section class="page-intro">
      <p>
        ReAct 循环「思考 → 调工具 → 再思考」的完整演示：注册 <code>read_file</code> / <code>write_file</code>
        两个沙箱文件工具，<code>LogToolInterceptor</code> 在每次工具调用前后打印中文日志，
        <code>MemorySaver</code> 让同一 <code>threadId</code> 的多轮对话共享记忆。
      </p>
    </section>

    <AgentChatPanel
      base="/api/class23"
      chat-path="/react/chat"
      port="8106"
      intro="工具只能读写沙箱目录（agent.workspace，默认 ./agent-workspace）内的文件。"
      :examples="['把 Hello ReactAgent 写入 demo.txt，再读出来确认一下', '读取 demo.txt 的内容', '帮我总结一下你能做什么']"
    />
  
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class23" />
      </aside>
    </div>
  </div>
</template>
