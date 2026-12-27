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
        自然语言查库（NL2SQL）：Agent 按固定流程调用四个工具 ——
        <code>list_tables</code>（列出表）→ <code>get_schema</code>（看字段）→ <code>check_sql</code>（只读校验）→
        <code>execute_query</code>（执行查询，最多 10 行），最后用中文总结结果。
        演示库为 H2 内存库，包含 <code>customers</code>（客户）、<code>products</code>（商品）、<code>orders</code>（订单）三张表。
      </p>
    </section>

    <AgentChatPanel
      base="/api/class25"
      chat-path="/sql/chat"
      port="8106"
      intro="工具层会拒绝非 SELECT 语句和写操作关键字，保证只读安全。"
      :examples="['有哪些表？每张表各有多少条数据？', '销售额最高的商品类别是什么？', '查询所有金牌客户的订单总金额']"
    />
  
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class25" />
      </aside>
    </div>
  </div>
</template>
