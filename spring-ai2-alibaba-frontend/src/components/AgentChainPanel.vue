<script setup lang="ts">
import type { ChainLayer, CourseChain } from '../data/agentChains'
import EndpointTag from './EndpointTag.vue'

/**
 * 课程右侧「调用链路说明」面板：
 * 展示某个课程接口从前端到后端实际经过的 Spring AI / Spring AI Alibaba 技术链，
 * 与页面左侧的按钮、接口标签一一呼应，辅助对照源码学习。
 */
defineProps<{
  chain: CourseChain
}>()

const layerLabel: Record<ChainLayer, string> = {
  frontend: '前端',
  web: 'Spring MVC',
  agent: 'Agent 框架',
  model: '模型 / Spring AI',
  tool: '工具调用',
  data: '数据 / SDK',
  protocol: 'A2A / 协议',
  init: '启动初始化'
}
</script>

<template>
  <aside class="chain-panel">
    <div class="chain-head">
      <div class="chain-title">
        <span class="chain-title-dot"></span>
        调用链路说明
      </div>
      <p class="chain-summary">{{ chain.summary }}</p>
      <div class="chain-techs">
        <span v-for="t in chain.mainTechs" :key="t" class="tech-chip">{{ t }}</span>
      </div>
    </div>

    <div v-for="(api, idx) in chain.chains" :key="idx" class="chain-block">
      <div class="chain-block-head">
        <span class="chain-block-title">{{ api.title }}</span>
        <EndpointTag :method="api.method" :path="api.path" :port="api.port" />
      </div>
      <ol class="chain-steps">
        <li v-for="(step, i) in api.steps" :key="i" class="chain-step" :class="step.layer">
          <div class="step-head">
            <span class="step-index">{{ i + 1 }}</span>
            <div class="step-title-wrap">
              <span class="step-tech">{{ step.tech }}</span>
              <span class="step-meta">
                <span class="step-layer">{{ layerLabel[step.layer] || step.layer }}</span>
                <span v-if="step.source" class="step-source">{{ step.source }}</span>
              </span>
            </div>
          </div>
          <p class="step-desc">{{ step.desc }}</p>
        </li>
      </ol>
    </div>

    <div class="chain-foot">
      说明：步骤按「请求进入 → 处理 → 返回」的实际顺序排列，标签对应后端源码中的类 / 技术点。
    </div>
  </aside>
</template>

<style scoped>
.chain-panel {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 14px 14px 12px;
  font-size: 12px;
  color: #374151;
}
.chain-head { padding-bottom: 10px; border-bottom: 1px solid #f1f5f9; }
.chain-title {
  display: flex; align-items: center; gap: 7px;
  font-size: 14px; font-weight: 700; color: #111827; margin-bottom: 6px;
}
.chain-title-dot {
  width: 8px; height: 8px; border-radius: 50%;
  background: #2563eb; box-shadow: 0 0 0 3px #dbeafe; flex-shrink: 0;
}
.chain-summary { margin: 0 0 8px; font-size: 12px; line-height: 1.7; color: #4b5563; }
.chain-techs { display: flex; flex-wrap: wrap; gap: 5px; }
.tech-chip {
  font-size: 11px; padding: 1px 7px; border-radius: 999px;
  background: #f1f5f9; color: #334155; border: 1px solid #e2e8f0;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.chain-block { padding-top: 12px; }
.chain-block + .chain-block { border-top: 1px dashed #e5e7eb; margin-top: 12px; }
.chain-block-head { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-bottom: 8px; }
.chain-block-title { font-size: 12px; font-weight: 700; color: #1f2937; }

.chain-steps { list-style: none; margin: 0; padding: 0; }
.chain-step {
  position: relative;
  padding: 0 0 10px 24px;
  border-left: 1px dashed #e2e8f0;
  margin-left: 7px;
}
.chain-step:last-child { padding-bottom: 2px; border-left-color: transparent; }
.chain-step::before {
  content: '';
  position: absolute; left: -5px; top: 3px;
  width: 9px; height: 9px; border-radius: 50%;
  background: #94a3b8; border: 2px solid #fff; box-shadow: 0 0 0 1px #e2e8f0;
}
/* 不同层次用不同圆点颜色：前端 / Spring MVC / Agent / 模型 / 工具 / 数据 / 协议 */
.chain-step.frontend::before { background: #64748b; }
.chain-step.web::before { background: #0ea5e9; }
.chain-step.agent::before { background: #7c3aed; }
.chain-step.model::before { background: #059669; }
.chain-step.tool::before { background: #d97706; }
.chain-step.data::before { background: #475569; }
.chain-step.protocol::before { background: #db2777; }
.chain-step.init::before { background: #b45309; }

.step-head { display: flex; gap: 6px; align-items: flex-start; }
.step-index {
  flex-shrink: 0; min-width: 16px; height: 16px; line-height: 16px; text-align: center;
  border-radius: 4px; background: #f1f5f9; color: #64748b; font-size: 10px; font-weight: 600;
  margin-top: 1px;
}
.step-title-wrap { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.step-tech {
  font-size: 12px; font-weight: 600; color: #111827; line-height: 1.45;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace; word-break: break-all;
}
.step-meta { display: flex; flex-wrap: wrap; gap: 4px; align-items: center; }
.step-layer {
  font-size: 10px; padding: 0 5px; border-radius: 4px;
  background: #eff6ff; color: #1d4ed8; line-height: 1.6;
}
.chain-step.model .step-layer { background: #ecfdf5; color: #047857; }
.chain-step.agent .step-layer { background: #f5f3ff; color: #6d28d9; }
.chain-step.tool .step-layer { background: #fffbeb; color: #b45309; }
.chain-step.data .step-layer { background: #f8fafc; color: #475569; }
.chain-step.protocol .step-layer { background: #fdf2f8; color: #be185d; }
.chain-step.frontend .step-layer { background: #f1f5f9; color: #475569; }
.step-source { font-size: 10px; color: #94a3b8; line-height: 1.5; }
.step-desc { margin: 4px 0 0; font-size: 11.5px; line-height: 1.65; color: #64748b; }

.chain-foot {
  margin-top: 12px; padding-top: 8px; border-top: 1px solid #f1f5f9;
  font-size: 11px; color: #9ca3af; line-height: 1.6;
}
</style>
