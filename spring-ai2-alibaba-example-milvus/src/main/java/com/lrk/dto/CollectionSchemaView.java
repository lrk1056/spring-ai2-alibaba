package com.lrk.dto;

import java.util.List;
import java.util.Map;

/**
 * Collection 结构与状态的只读视图，供前端展示“建表结果”。
 *
 * @param exists  集合是否存在
 * @param loaded  是否已 load 到查询节点
 * @param message 不存在或异常时的说明
 */
public record CollectionSchemaView(String database,
                                   String collection,
                                   boolean exists,
                                   boolean loaded,
                                   List<FieldView> fields,
                                   List<IndexView> indexes,
                                   String message) {

    /**
     * 字段定义。
     *
     * @param type        Milvus 数据类型，如 VarChar / FloatVector / JSON
     * @param primaryKey  是否主键
     * @param params      类型参数，如 max_length、dim
     */
    public record FieldView(String name, String type, boolean primaryKey, Map<String, String> params) {
    }

    /**
     * 索引定义。
     *
     * @param field       建索引的字段
     * @param indexName   索引名称
     * @param indexType   索引类型
     * @param metricType  度量方式
     * @param params      索引参数，如 nlist、M、efConstruction
     */
    public record IndexView(String field,
                            String indexName,
                            String indexType,
                            String metricType,
                            Map<String, String> params) {
    }
}
