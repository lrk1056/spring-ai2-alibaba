<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AgentChatPanel from '../components/AgentChatPanel.vue'
import AgentChainPanel from '../components/AgentChainPanel.vue'
import { agentChains } from '../data/agentChains'

interface Booking {
  bookingNumber: string
  customerName: string
  flightNumber: string
  origin: string
  destination: string
  date: string
  status: string
}

const bookings = ref<Booking[]>([])
const loadError = ref('')
const loading = ref(false)

async function loadBookings() {
  loading.value = true
  try {
    const res = await fetch('/api/class29/flight/bookings')
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    bookings.value = await res.json()
    loadError.value = ''
  } catch (e) {
    loadError.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

async function resetDemo() {
  await fetch('/api/class29/flight/reset', { method: 'POST' })
  await loadBookings()
}

onMounted(loadBookings)
</script>

<template>
  <div class="view agent-view">
    <div class="agent-layout">
      <div class="agent-main">
    <section class="page-intro">
      <p>
        航班预订客服场景：Agent 注册了
        <code>get_booking_details</code> / <code>change_booking_date</code> / <code>cancel_booking</code>
        三个工具，数据保存在内存中（<code>FlightBookingService</code>）。
        左侧对话后点击右侧「刷新预订」，可以对照查看改期 / 取消是否真正落到了后端数据里。
      </p>
    </section>

    <div class="agent-grid">
      <AgentChatPanel
        base="/api/class29"
        chat-path="/flight/chat"
        port="8109"
        intro="演示预订编号：0000001（张三）、0000002（李四）、0000003（王五）。"
        :examples="['查一下预订 0000001 的详情', '把预订 0000002 的日期改到 2026-05-01', '取消预订 0000003']"
      />

      <div class="agent-card bookings-card">
        <div class="agent-card-head">
          <div class="agent-card-title">
            当前预订数据
            <span class="agent-card-sub">共 {{ bookings.length }} 条</span>
          </div>
          <div class="action-row bookings-actions">
            <div class="btn-with-ep">
              <button class="btn small" :disabled="loading" @click="loadBookings">{{ loading ? '刷新中…' : '刷新预订' }}</button>
              <span class="btn-ep">GET /flight/bookings</span>
            </div>
            <div class="btn-with-ep">
              <button class="btn small danger" @click="resetDemo">重置演示数据</button>
              <span class="btn-ep">POST /flight/reset</span>
            </div>
          </div>
        </div>

        <p v-if="loadError" class="bookings-error">加载失败：{{ loadError }}</p>
        <div class="result-table">
          <table>
            <thead>
              <tr><th>编号</th><th>乘客</th><th>航班</th><th>行程</th><th>日期</th><th>状态</th></tr>
            </thead>
            <tbody>
              <tr v-for="b in bookings" :key="b.bookingNumber">
                <td><code>{{ b.bookingNumber }}</code></td>
                <td>{{ b.customerName }}</td>
                <td>{{ b.flightNumber }}</td>
                <td>{{ b.origin }} → {{ b.destination }}</td>
                <td>{{ b.date }}</td>
                <td>
                  <span class="status-tag" :class="{ cancelled: b.status === '已取消' }">{{ b.status }}</span>
                </td>
              </tr>
              <tr v-if="!bookings.length && !loadError">
                <td colspan="6" class="empty-cell">暂无预订数据，点击「刷新预订」或「重置演示数据」</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  
      </div>

      <aside class="agent-aside">
        <AgentChainPanel :chain="agentChains.class29" />
      </aside>
    </div>
  </div>
</template>

<style scoped>
.agent-grid { grid-template-columns: 1fr; }
/* 课程29：中间对话窗口高度稍微收小一点，给下方预订数据留出更多可视空间 */
.chat-card :deep(.message-list) { height: calc(100vh - 500px); max-height: 520px; }
.bookings-card { margin-bottom: 0; }
.bookings-actions { gap: 12px; }
.bookings-error { color: #dc2626; font-size: 12px; margin: 0 0 8px; }
.status-tag { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 11px; background: #dcfce7; color: #166534; }
.status-tag.cancelled { background: #fee2e2; color: #b91c1c; }
.empty-cell { text-align: center; color: #9ca3af; padding: 24px 0 !important; }
</style>
