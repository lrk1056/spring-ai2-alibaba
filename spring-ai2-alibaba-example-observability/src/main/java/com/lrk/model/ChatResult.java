package com.lrk.model;

/**
 * 同步聊天响应：答案 + 链路信息，前端可凭 traceId 到 Zipkin 查看完整调用链。
 */
public record ChatResult(String answer, String traceId, long elapsedMs) {
}
