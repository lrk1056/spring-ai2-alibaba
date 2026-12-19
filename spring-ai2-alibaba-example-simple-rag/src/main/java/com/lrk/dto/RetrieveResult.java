package com.lrk.dto;

import java.util.List;

/**
 * 纯向量检索结果（不调用聊天模型）。
 *
 * @param query     原始问题
 * @param topK      请求的 topK
 * @param threshold 请求的相似度阈值
 * @param chunks    命中片段，按相似度降序
 * @param latencyMs 检索耗时
 */
public record RetrieveResult(String query, int topK, double threshold, List<DocumentChunkView> chunks, long latencyMs) {
}
