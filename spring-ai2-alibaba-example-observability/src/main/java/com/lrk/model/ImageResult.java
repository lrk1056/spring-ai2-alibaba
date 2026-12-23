package com.lrk.model;

/**
 * 文生图响应：返回 DashScope 图片地址，由浏览器直接加载；traceId 用于 Zipkin 查询。
 */
public record ImageResult(String url, long elapsedMs, String traceId) {
}
