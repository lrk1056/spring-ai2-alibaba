package com.lrk.model;

/**
 * 自定义 ObservationHandler 采集到的一次观测事件（开始 / 结束 / 异常），
 * 序列化为 JSON 供前端展示 Handler 的生命周期。
 *
 * @param id            事件序号
 * @param traceId       所属链路 ID，可与 Zipkin 中的 trace 对应
 * @param operationName 观测操作名（如 chat）
 * @param contextualName 上下文名称
 * @param phase         事件阶段：开始 / 结束 / 异常
 * @param timestamp     事件时间（毫秒时间戳）
 * @param durationMs    仅“结束”阶段有值：本次观测耗时
 * @param detail        低基数标签等补充信息
 */
public record ObservationEvent(long id,
                               String traceId,
                               String operationName,
                               String contextualName,
                               String phase,
                               long timestamp,
                               Long durationMs,
                               String detail) {
}
