# 课程29 · 航班预订客服 Agent — 学习笔记

## 目标
实现一个业务场景完整的客服 Agent：领域数据 + 工具集（查询/改期/取消） + 客服系统提示 + 对话与数据联动展示。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-flight`（端口 8109）
- 数据：`data.Booking`（record：bookingNumber / customerName / flightNumber / origin / destination / date / status）
- 服务：`service.FlightBookingService`（`ConcurrentHashMap` 内存存储，初始 3 条演示预订，支持 reset）
- 工具：`service.BookingTools` → `get_booking_details`、`change_booking_date`、`cancel_booking`
- 配置：`config.FlightAgentConfig`（ReactAgent + MemorySaver + BookingTools）
- 接口：`controller.FlightController`
  - `POST /flight/chat`（{message, threadId}）
  - `GET /flight/bookings`、`GET /flight/bookings/{bookingNumber}`
  - `POST /flight/reset`

## 核心要点
1. 预订编号为 7 位字符串（`0000001` / `0000002` / `0000003`），只有「已确认」状态允许改期与取消。
2. 系统提示要求：涉及预订信息必须调用工具，不得编造；用户未给预订编号时先询问。
3. 原示例的 Thymeleaf 页面改为由 `spring-ai2-alibaba-frontend` 的 `/class29` 页面承接：左侧对话，右侧通过 REST 拉取预订列表，可「刷新预订」查看改期/取消后的状态。

## 接口示例
```json
POST /flight/chat
{ "message": "把预订 0000002 的日期改到 2026-05-01", "threadId": "flight-demo-1" }
```

## 前端
页面 `/class29`（`FlightBookingView.vue`），代理 `/api/class29` → 8109。

## 降级与配置
- 无需数据库；未配置 `AI_DASHSCOPE_API_KEY` 时对话返回友好提示，预订列表接口仍可用。
