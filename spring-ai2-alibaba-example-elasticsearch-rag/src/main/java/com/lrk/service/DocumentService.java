package com.lrk.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.lrk.dto.DocumentView;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.elasticsearch.autoconfigure.ElasticsearchVectorStoreProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 文档 CRUD 与检索：向量检索委托 Spring AI 的 VectorStore 抽象（底层 ElasticsearchVectorStore），
 * 文档计数走 ElasticsearchClient 的 count API。
 */
@Service
public class DocumentService {

    private final VectorStore vectorStore;
    private final ElasticsearchClient elasticsearchClient;
    private final ElasticsearchVectorStoreProperties esProperties;

    /**
     * 构造器注入三个协作对象：
     *
     * @param vectorStore        Spring AI 向量库抽象，底层是 ElasticsearchVectorStore（kNN 检索 + 写入 + 删除）
     * @param elasticsearchClient Boot 自动装配的 ES Java 客户端（count 等原生 API 走它）
     * @param esProperties       spring.ai.vectorstore.elasticsearch.* 配置（取索引名）
     */
    public DocumentService(VectorStore vectorStore, ElasticsearchClient elasticsearchClient, ElasticsearchVectorStoreProperties esProperties) {
        this.vectorStore = vectorStore;
        this.elasticsearchClient = elasticsearchClient;
        this.esProperties = esProperties;
    }

    /**
     * 当前向量库对应的 ES 索引名。
     *
     * @return spring.ai.vectorstore.elasticsearch.index-name 配置值
     */
    public String indexName() {
        return esProperties.getIndexName();
    }

    /**
     * 索引内文档总数（ES count API）。
     *
     * <p>语料初始化与前端状态栏都用它；索引不存在（首次启动还没建索引）时视为 0。</p>
     *
     * @return 文档数；索引不存在时返回 0
     */
    public long countDocuments() {
        try {
            return elasticsearchClient.count(c -> c.index(esProperties.getIndexName())).count();
        } catch (ElasticsearchException e) {
            // index_not_found_exception 等情况按空索引处理
            return 0;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 新增文档：生成 UUID 作 ID，交给 VectorStore 向量化后写入 ES。
     *
     * <p>ES 默认 1 秒 refresh，写入后约 1 秒才能被检索到。</p>
     *
     * @param content  文档正文
     * @param metadata 元数据（如 category / keyword）
     * @return 生成的文档 ID
     */
    public String addDocument(String content, Map<String, Object> metadata) {
        String id = UUID.randomUUID().toString();
        // new Document(id, text, metadata)：三个参数分别对应 _id、content 字段、metadata 字段
        vectorStore.add(List.of(new Document(id, content, metadata)));
        return id;
    }

    /**
     * 纯 kNN 语义检索，返回视图对象（含 score），供接口直接返回前端。
     *
     * @param query 检索语句
     * @param topK  返回条数
     * @return 按相似度降序的文档视图
     */
    public List<DocumentView> searchTop(String query, int topK) {
        return searchDocuments(query, topK).stream()
                .map(DocumentView::from)
                .toList();
    }

    /**
     * 纯 kNN 语义检索，返回原始 Document（供精排等后处理使用）。
     *
     * <p>SearchRequest 只设置 query 与 topK；相似度阈值默认 0（接受所有召回）。</p>
     *
     * @param query 检索语句
     * @param topK  返回条数
     * @return 按相似度降序的原始文档
     */
    public List<Document> searchDocuments(String query, int topK) {
        return vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(topK)
                .build());
    }

    /**
     * 按 ID 删除文档。
     *
     * @param id 文档 ID
     */
    public void deleteDocument(String id) {
        vectorStore.delete(List.of(id));
    }
}
