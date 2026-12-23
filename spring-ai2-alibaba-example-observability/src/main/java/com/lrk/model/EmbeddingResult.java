package com.lrk.model;

/**
 * 向量化响应：只回传维度与耗时，避免把上千维向量直接丢给页面。
 */
public record EmbeddingResult(int dimension, long elapsedMs, String traceId) {
}
