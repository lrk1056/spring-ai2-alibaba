package com.lrk.dto;

import java.util.Map;

/**
 * 新增 / 修改文档的请求体。
 *
 * @param id       文档 ID，可省略；省略时生成 UUID。Milvus 主键为 VARCHAR(36)
 * @param content  文档正文（会被向量化）
 * @param metadata 业务元数据，例如 category / source / tags
 */
public record DocumentRequest(String id, String content, Map<String, Object> metadata) {
}
