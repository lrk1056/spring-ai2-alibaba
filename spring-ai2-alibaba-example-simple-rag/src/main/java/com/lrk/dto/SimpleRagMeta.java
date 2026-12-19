package com.lrk.dto;

/**
 * 运行状态。
 *
 * @param ready          是否配置了 DashScope API Key
 * @param chatModel      聊天模型名
 * @param embeddingModel 嵌入模型名
 * @param vectorStore    向量库实现
 * @param indexName      Redis 索引名
 * @param lastIngest     本进程内最近一次入库结果，未入库为 null
 */
public record SimpleRagMeta(boolean ready, String chatModel, String embeddingModel, String vectorStore, String indexName, IngestResult lastIngest) {
}
