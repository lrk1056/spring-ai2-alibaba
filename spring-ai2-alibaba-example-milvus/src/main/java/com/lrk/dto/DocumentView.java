package com.lrk.dto;

import org.springframework.ai.document.Document;

import java.util.Map;

/**
 * 返回给前端的文档视图。
 *
 * @param score 仅相似度检索时有值；普通查询为 null
 */
public record DocumentView(String id, String content, Map<String, Object> metadata, Double score) {

    public static DocumentView from(Document document) {
        return new DocumentView(document.getId(), document.getText(), document.getMetadata(), document.getScore());
    }

}
