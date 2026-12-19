package com.lrk.dto;

import org.springframework.ai.document.Document;

/**
 * 检索命中的文档片段。
 *
 * @param id         向量库文档 ID
 * @param source     来源文件名
 * @param fileType   文件类型
 * @param chunkIndex 原文件中的片段序号
 * @param score      相似度分数（越高越相关）
 * @param text       片段正文
 */
public record DocumentChunkView(String id, String source, String fileType, Integer chunkIndex, Double score, String text) {

    public static DocumentChunkView from(Document document) {
        Object source = document.getMetadata().get("source");
        Object fileType = document.getMetadata().get("fileType");
        Object chunkIndex = document.getMetadata().get("chunkIndex");
        return new DocumentChunkView(
                document.getId(),
                source == null ? "unknown" : source.toString(),
                fileType == null ? "unknown" : fileType.toString(),
                chunkIndex instanceof Number number ? number.intValue() : null,
                document.getScore(),
                document.getText());
    }
}
