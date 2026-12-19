package com.lrk.dto;

/**
 * 检索请求。字段可为空，服务端使用默认值。
 *
 * @param query       检索问题
 * @param topK        返回片段数，默认 4
 * @param threshold   相似度阈值，默认 0.35
 */
public record RetrieveRequest(String query, Integer topK, Double threshold) {
}
