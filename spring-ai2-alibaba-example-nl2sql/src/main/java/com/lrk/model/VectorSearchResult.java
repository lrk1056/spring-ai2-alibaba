package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 向量检索结果：文档内容、相似度与元数据。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class VectorSearchResult {

    private String id;

    private String text;

    private Double score;

    private Map<String, Object> metadata;
}
