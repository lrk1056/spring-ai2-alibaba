package com.lrk.dto;

/**
 * 创建 Collection 的请求参数。
 *
 * <p>集合名固定使用配置中的 {@code spring.ai.vectorstore.milvus.collection-name}，
 * 避免建出一个文档接口不会使用的“孤立集合”。</p>
 *
 * @param dimension   向量维度，省略时取配置值；必须与 Embedding 模型输出维度一致
 * @param indexType   索引类型：IVF_FLAT / HNSW / FLAT / AUTOINDEX
 * @param metricType  度量方式：COSINE / L2 / IP
 * @param nlist       IVF 系列的聚类数，仅 IVF_FLAT 等索引起作用
 */
public record CollectionRequest(Integer dimension, String indexType, String metricType, Integer nlist) {
}
