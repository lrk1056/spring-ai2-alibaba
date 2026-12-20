package com.lrk.knowledge.dto;

/**
 * 云端知识库导入结果。
 *
 * @param documents 本次写入的文档片段数
 * @param indexName 百炼云端知识库索引名
 */
public record KnowledgeImportResult(int documents, String indexName) {
}
