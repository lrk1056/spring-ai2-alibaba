package com.lrk.service;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.lrk.dto.DocumentRequest;
import com.lrk.dto.DocumentView;
import com.lrk.dto.PageResult;
import io.milvus.client.MilvusServiceClient;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import io.milvus.grpc.MutationResult;
import io.milvus.grpc.QueryResults;
import io.milvus.param.R;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.QueryParam;
import io.milvus.param.dml.UpsertParam;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.response.QueryResultsWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.EmbeddingUtils;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusVectorStoreProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Milvus Collection 的文档级增删改查。
 *
 * <p>职责划分：</p>
 * <ul>
 *   <li>写入 / 向量检索走 Spring AI 的 {@link VectorStore}，由它负责调用 EmbeddingModel 生成向量；</li>
 *   <li>按主键读取、列出全部文档、统计数量走 Milvus 原生 client——
 *       VectorStore 只提供相似度检索，没有「按 ID 查 / 全量浏览」的 API；</li>
 *   <li>修改走 Milvus 原生 upsert：Spring AI 2.1.0 的 MilvusVectorStore 未实现
 *       {@code VectorStore#upsert}，直接 add 相同主键会在库中留下重复实体。</li>
 * </ul>
 */
@Service
public class MilvusDocumentService {

    private static final Logger log = LoggerFactory.getLogger(MilvusDocumentService.class);

    /**
     * Milvus 单次 query 的上限；课程演示数据量小，一次取回后本地排序分页即可。
     */
    private static final int MAX_LIST_SIZE = 1000;
    private static final int DELETE_BATCH = 100;
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,36}");
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {
    }.getType();

    private final VectorStore vectorStore;
    private final MilvusServiceClient milvusClient;
    private final MilvusVectorStoreProperties properties;
    private final EmbeddingModel embeddingModel;
    private final Gson gson = new Gson();

    public MilvusDocumentService(VectorStore vectorStore,
                                 MilvusServiceClient milvusClient,
                                 MilvusVectorStoreProperties properties,
                                 EmbeddingModel embeddingModel) {
        this.vectorStore = vectorStore;
        this.milvusClient = milvusClient;
        this.properties = properties;
        this.embeddingModel = embeddingModel;
    }

    // ------------------------------------------------------------------ 增

    public DocumentView add(DocumentRequest request) {
        String content = requireContent(request.content());
        String id = normalizeId(request.id());
        if (getOrNull(id) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "文档 ID 已存在: " + id);
        }
        Map<String, Object> metadata = sanitizeMetadata(request.metadata());
        metadata.put("createdAt", Instant.now().toString());

        vectorStore.add(List.of(Document.builder().id(id).text(content).metadata(metadata).build()));

        DocumentView saved = getOrNull(id);
        if (saved == null) {
            throw new IllegalStateException("写入后未查询到文档，请检查 Milvus 一致性或索引状态");
        }
        log.info("新增文档 id={} collection={}", id, properties.getCollectionName());
        return saved;
    }

    // ------------------------------------------------------------------ 查

    public DocumentView get(String id) {
        DocumentView view = getOrNull(id);
        if (view == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文档不存在: " + id);
        }
        return view;
    }

    public DocumentView getOrNull(String id) {
        validateId(id);
        List<QueryResultsWrapper.RowRecord> rows = queryRows(idEquals(id), 1L, 0L);
        return rows.isEmpty() ? null : toView(rows.get(0));
    }

    public PageResult<DocumentView> list(int limit, int offset) {
        int pageSize = Math.min(Math.max(limit, 1), 100);
        int start = Math.max(offset, 0);
        if (!hasCollection()) {
            return new PageResult<>(List.of(), 0, pageSize, start);
        }

        List<DocumentView> all = queryRows(idField() + " != \"\"", MAX_LIST_SIZE, 0L).stream()
                .map(this::toView)
                .sorted(Comparator
                        .comparing((DocumentView v) -> Objects.toString(v.metadata().get("createdAt"), ""))
                        .reversed()
                        .thenComparing(DocumentView::id))
                .toList();

        int total = all.size();
        List<DocumentView> items = start >= total
                ? List.of()
                : all.subList(start, Math.min(start + pageSize, total));
        return new PageResult<>(items, total, pageSize, start);
    }

    public Map<String, Object> stats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("database", properties.getDatabaseName());
        stats.put("collection", properties.getCollectionName());
        stats.put("embeddingDimension", properties.getEmbeddingDimension());
        stats.put("metricType", properties.getMetricType().name());
        stats.put("indexType", properties.getIndexType().name());
        if (!hasCollection()) {
            stats.put("exists", false);
            stats.put("documentCount", 0);
            stats.put("documentCountCapped", false);
            return stats;
        }
        List<QueryResultsWrapper.RowRecord> rows = queryRows(idField() + " != \"\"", MAX_LIST_SIZE, 0L);
        stats.put("exists", true);
        stats.put("documentCount", rows.size());
        stats.put("documentCountCapped", rows.size() >= MAX_LIST_SIZE);
        return stats;
    }

    // ------------------------------------------------------------------ 改

    public DocumentView update(String id, DocumentRequest request) {
        validateId(id);
        DocumentView existing = get(id);
        String content = requireContent(request.content());

        Map<String, Object> metadata = sanitizeMetadata(request.metadata());
        metadata.putIfAbsent("createdAt", existing.metadata().get("createdAt"));
        metadata.put("updatedAt", Instant.now().toString());

        upsertNative(id, content, metadata);
        return get(id);
    }

    // ------------------------------------------------------------------ 删

    public void delete(String id) {
        get(id);
        vectorStore.delete(List.of(id));
        if (getOrNull(id) != null) {
            throw new IllegalStateException("删除未生效: " + id);
        }
        log.info("删除文档 id={}", id);
    }

    public int clear() {
        List<String> ids = new ArrayList<>();
        for (QueryResultsWrapper.RowRecord row : queryRows(idField() + " != \"\"", MAX_LIST_SIZE, 0L)) {
            ids.add(String.valueOf(row.get(idField())));
        }
        for (int from = 0; from < ids.size(); from += DELETE_BATCH) {
            vectorStore.delete(ids.subList(from, Math.min(from + DELETE_BATCH, ids.size())));
        }
        log.info("清空集合 {}，共删除 {} 条", properties.getCollectionName(), ids.size());
        return ids.size();
    }

    // ------------------------------------------------------------------ 检索

    public List<DocumentView> search(String query, int topK, double threshold) {
        if (!StringUtils.hasText(query)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "query 不能为空");
        }
        SearchRequest searchRequest = SearchRequest.builder()
                .query(query)
                .topK(Math.min(Math.max(topK, 1), 20))
                .similarityThreshold(threshold)
                .build();
        return vectorStore.similaritySearch(searchRequest).stream().map(DocumentView::from).toList();
    }

    /**
     * 预置课程演示数据；ID 固定，重复调用只补齐缺失部分。
     */
    public int seed() {
        List<DocumentRequest> seeds = List.of(
                new DocumentRequest("seed-milvus", """
                        Milvus 是面向向量相似度检索的分布式数据库。一个 Milvus 实例里可以创建多个 Collection，
                        Collection 类似关系库的表，Schema 至少包含主键、向量字段，以及可选的 VARCHAR / JSON 标量字段。
                        本课程的集合使用 doc_id(VARCHAR 36)、content(VARCHAR 65535)、metadata(JSON) 和 embedding(FLOAT_VECTOR) 四个字段。
                        """, Map.of("category", "向量库", "source", "课程讲义")),
                new DocumentRequest("seed-spring-ai", """
                        Spring AI 通过 VectorStore 抽象屏蔽不同向量库的差异，提供 add、delete、similaritySearch 等能力。
                        Milvus 的自动配置类会根据 spring.ai.vectorstore.milvus.* 创建 MilvusServiceClient 和 MilvusVectorStore，
                        initialize-schema=true 时启动阶段自动建库、建集合、建索引并加载集合。
                        """, Map.of("category", "Spring AI", "source", "课程讲义")),
                new DocumentRequest("seed-rag", """
                        RAG（检索增强生成）先从知识库召回与问题相关的文档片段，再把片段作为上下文交给大模型生成答案。
                        它的价值是让模型基于私有资料回答，降低幻觉，并且可以给出处；缺点是效果高度依赖切分、嵌入和召回质量。
                        回答时要坚持「只依据参考资料」，资料没有覆盖的内容应明确说明不知道。
                        """, Map.of("category", "RAG", "source", "课程讲义")),
                new DocumentRequest("seed-advisor", """
                        QuestionAnswerAdvisor 是 Spring AI 提供的 RAG Advisor：请求进入 ChatClient 时先按用户问题做向量检索，
                        把命中的文档拼进提示词，再调用模型。它常与系统提示词配合使用，系统提示词负责约束角色、语气和
                        「资料不足时如何回答」，Advisor 负责注入检索上下文。
                        """, Map.of("category", "Spring AI", "source", "课程讲义"))
        );

        int added = 0;
        for (DocumentRequest seed : seeds) {
            if (getOrNull(seed.id()) == null) {
                add(new DocumentRequest(seed.id(), seed.content(), new LinkedHashMap<>(seed.metadata())));
                added++;
            }
        }
        return added;
    }

    // ------------------------------------------------------------------ 内部方法

    /**
     * 原生 upsert：一条记录的所有字段都要重新给出，因此这里重新做一次嵌入。
     * 相比 delete + add，upsert 不会出现「旧版本已删、新版本未可见」的中间态。
     */
    private void upsertNative(String id, String content, Map<String, Object> metadata) {
        float[] embedding = embeddingModel.embed(content);
        JsonObject metadataJson = gson.fromJson(gson.toJson(metadata), JsonObject.class);

        List<InsertParam.Field> fields = List.of(
                new InsertParam.Field(idField(), List.of(id)),
                new InsertParam.Field(contentField(), List.of(content)),
                new InsertParam.Field(metadataField(), List.of(metadataJson)),
                new InsertParam.Field(embeddingField(), List.of(EmbeddingUtils.toList(embedding)))
        );

        UpsertParam param = UpsertParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .withFields(fields)
                .build();

        R<MutationResult> response = milvusClient.upsert(param);
        if (response.getException() != null) {
            throw new IllegalStateException("Milvus upsert 失败: " + response.getMessage(), response.getException());
        }
    }

    private boolean hasCollection() {
        R<Boolean> response = milvusClient.hasCollection(HasCollectionParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .build());
        return response.getException() == null && Boolean.TRUE.equals(response.getData());
    }

    private List<QueryResultsWrapper.RowRecord> queryRows(String expression, long limit, long offset) {
        QueryParam param = QueryParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .withConsistencyLevel(ConsistencyLevelEnum.STRONG)
                .withExpr(expression)
                .withOutFields(List.of(idField(), contentField(), metadataField()))
                .withLimit(limit)
                .withOffset(offset)
                .build();

        R<QueryResults> response = milvusClient.query(param);
        if (response.getException() != null) {
            throw new IllegalStateException("Milvus query 失败: " + response.getMessage(), response.getException());
        }
        if (response.getData() == null) {
            return List.of();
        }
        return new QueryResultsWrapper(response.getData()).getRowRecords();
    }

    private DocumentView toView(QueryResultsWrapper.RowRecord row) {
        String id = Objects.toString(row.get(idField()), "");
        String content = Objects.toString(row.get(contentField()), "");
        return new DocumentView(id, content, parseMetadata(row.get(metadataField())), null);
    }

    private Map<String, Object> parseMetadata(Object value) {
        if (value == null) {
            return new LinkedHashMap<>();
        }
        try {
            if (value instanceof JsonObject jsonObject) {
                return gson.fromJson(jsonObject, MAP_TYPE);
            }
            if (value instanceof JsonElement element) {
                return gson.fromJson(element, MAP_TYPE);
            }
            if (value instanceof Map<?, ?> map) {
                Map<String, Object> result = new LinkedHashMap<>();
                map.forEach((k, v) -> result.put(String.valueOf(k), v));
                return result;
            }
            return gson.fromJson(String.valueOf(value), MAP_TYPE);
        } catch (Exception e) {
            log.warn("解析 metadata 失败，原值将按文本返回: {}", value, e);
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("raw", String.valueOf(value));
            return fallback;
        }
    }

    private Map<String, Object> sanitizeMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> clean = new LinkedHashMap<>();
        metadata.forEach((key, value) -> {
            if (StringUtils.hasText(key) && value != null) {
                clean.put(key, value);
            }
        });
        return clean;
    }

    private static String requireContent(String content) {
        if (!StringUtils.hasText(content)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "content 不能为空");
        }
        if (content.length() > 65535) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "content 超过 Milvus VARCHAR(65535) 上限");
        }
        return content;
    }

    private static String normalizeId(String rawId) {
        if (!StringUtils.hasText(rawId)) {
            return UUID.randomUUID().toString();
        }
        String id = rawId.trim();
        validateId(id);
        return id;
    }

    private static void validateId(String id) {
        if (id == null || !SAFE_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "文档 ID 只允许 1-36 位字母、数字、下划线或短横线: " + id);
        }
    }

    private String idEquals(String id) {
        return idField() + " == \"" + id + "\"";
    }

    private String idField() {
        return properties.getIdFieldName();
    }

    private String contentField() {
        return properties.getContentFieldName();
    }

    private String metadataField() {
        return properties.getMetadataFieldName();
    }

    private String embeddingField() {
        return properties.getEmbeddingFieldName();
    }
}
