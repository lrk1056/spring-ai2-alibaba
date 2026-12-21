package com.lrk.dto;

import org.springframework.ai.document.Document;

import java.util.Map;

/**
 * 返回给前端的文档视图。
 *
 * @param id       文档 ID
 * @param content  原文
 * @param metadata 元数据（category、source 等）
 * @param score    相似度 / 相关性得分，可能为 null
 */
public record DocumentView(String id, String content, Map<String, Object> metadata, Double score) {

    public static DocumentView from(Document document) {
        return new DocumentView(document.getId(), document.getText(), document.getMetadata(), document.getScore());
    }
}
