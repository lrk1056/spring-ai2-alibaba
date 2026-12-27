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
        Agentic RAG：启动时把 classpath 下的知识文档切片写入内存向量库 <code>SimpleVectorStore</code>，
        再把 <code>retrieve_knowledge</code> 注册成工具，由模型自主决定是否检索知识库、检索几次，
        回答末尾会标注参考文档的文件名。知识库覆盖 Spring AI Alibaba 简介、ReactAgent 用法、工具调用、Skills 机制。
      </p>
    </section>

    <AgentChatPanel
      base="/api/class24"
      chat-path="/rag/chat"
      port="8106"
      intro="如果资料未覆盖问题，Agent 会直接说明资料不足，而不是编造。"
      :examples="['Spring AI Alibaba 是什么？', 'ReactAgent 怎么注册工具？', 'Skills 技能机制是怎么工作的？']"
    />
  
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class24" />
      </aside>
    </div>
  </div>
</template>
