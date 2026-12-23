package com.lrk.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.lrk.model.EvidenceRequest;
import com.lrk.model.VectorSearchRequest;
import com.lrk.model.VectorDocument;
import com.lrk.model.VectorSearchResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 表结构与业务知识的向量化管理。
 *
 * <p>表结构文档来自 H2 的 information_schema，一张表一条文档；业务知识由接口录入。
 * 两类文档用 metadata.vectorType 区分，召回时可以按类型过滤。</p>
 */
@Slf4j
@Service
public class SchemaVectorService {

    public static final String TYPE_SCHEMA = "schema";
    public static final String TYPE_EVIDENCE = "evidence";
    private static final String SCHEMA_PUBLIC = "PUBLIC";

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private VectorStore nl2SqlVectorStore;

    /**
     * 文档索引：SimpleVectorStore 不提供遍历能力，这里按同样生命周期记录已入库文档，
     * 供页面展示与删除使用；内容仍以向量库为准。
     */
    private final Map<String, VectorDocument> documentRegistry = new ConcurrentHashMap<>();

    /**
     * 当前库中的业务表（H2 默认大写表名）
     */
    public List<String> listTables() {
        return jdbcTemplate.queryForList("""
                select table_name from information_schema.tables
                where table_schema = 'PUBLIC' and table_type = 'BASE TABLE'
                order by table_name
                """, String.class);
    }

    /**
     * 把表结构写入向量库。传空表示全部业务表；同表重复初始化时按固定 id 覆盖，不会产生重复文档。
     *
     * @return 写入的文档条数
     */
    public int initSchema(List<String> tables) {
        List<String> allTables = listTables();
        List<String> targets = CollUtil.isEmpty(tables) ? allTables : tables.stream().map(table -> table.trim().toUpperCase(Locale.ROOT)).toList();

        List<String> missing = targets.stream().filter(table -> !allTables.contains(table)).toList();
        if (CollUtil.isNotEmpty(missing)) {
            throw new IllegalArgumentException("表不存在：" + missing + "，可用表：" + allTables);
        }
        // 构建文档
        log.info("开始写入表结构向量库表：" + targets);
        List<Document> documents = targets.stream().map(this::buildTableDocument).toList();
        nl2SqlVectorStore.add(documents);

        documents.forEach(this::register);
        log.info("表结构已写入向量库，共 {} 张表", documents.size());
        return documents.size();
    }

    /**
     * 写入业务知识，返回写入条数
     */
    public int addEvidence(List<EvidenceRequest> evidences) {
        log.info("开始写入业务知识向量库：{}", JSON.toJSONString(evidences));

        List<Document> documents = evidences.stream()
                .filter(evidence -> StrUtil.isNotBlank(evidence.getContent()))
                .map(evidence -> {
                    Map<String, Object> metadata = new LinkedHashMap<>();
                    metadata.put("vectorType", TYPE_EVIDENCE);
                    metadata.put("evidenceType", StrUtil.blankToDefault(evidence.getEvidenceType(), "term"));
                    metadata.put("title", StrUtil.blankToDefault(evidence.getTitle(), "未命名知识"));
                    return Document.builder()
                            .id("evidence:" + IdUtil.fastSimpleUUID())
                            .text(StrUtil.blankToDefault(evidence.getTitle(), "业务知识") + "：" + evidence.getContent())
                            .metadata(metadata)
                            .build();
                })
                .toList();
        if (CollUtil.isNotEmpty(documents)) {
            nl2SqlVectorStore.add(documents);
            documents.forEach(this::register);
        }
        return documents.size();
    }

    /**
     * 按语义检索向量库
     */
    public List<VectorSearchResult> search(VectorSearchRequest request) {
        List<Document> documents = recallDocuments(request.getQuery(), request.getVectorType(), request.getTopK());
        List<VectorSearchResult> results = new ArrayList<>();
        for (Document document : documents) {
            results.add(new VectorSearchResult(document.getId(), document.getText(), document.getScore(), document.getMetadata()));
        }
        return results;
    }

    /**
     * 按 id 删除一条文档
     */
    public void delete(String id) {
        if (StrUtil.isBlank(id)) {
            throw new IllegalArgumentException("id 不能为空");
        }
        nl2SqlVectorStore.delete(List.of(id));
        documentRegistry.remove(id);
    }

    /**
     * 当前向量库中的文档，可按 vectorType 过滤，按入库时间排序
     */
    public List<VectorDocument> listDocuments(String vectorType) {
        return documentRegistry.values().stream()
                .filter(document -> StrUtil.isBlank(vectorType) || vectorType.equals(document.getVectorType()))
                .sorted(Comparator.comparing(VectorDocument::getCreatedAt).thenComparing(VectorDocument::getId))
                .toList();
    }

    /**
     * 文档入库成功后登记到索引，页面据此显示「已入库」
     */
    private void register(Document document) {
        Map<String, Object> metadata = document.getMetadata();
        String vectorType = String.valueOf(metadata.get("vectorType"));
        String title = TYPE_SCHEMA.equals(vectorType) ? String.valueOf(metadata.get("tableName")) : StrUtil.blankToDefault((String) metadata.get("title"), "未命名知识");
        documentRegistry.put(document.getId(), VectorDocument.builder()
                .id(document.getId())
                .vectorType(vectorType)
                .title(title)
                .text(document.getText())
                .evidenceType((String) metadata.get("evidenceType"))
                .createdAt(LocalDateTime.now().withNano(0))
                .build());
    }

    /**
     * 召回指定类型的文档；vectorType 为空表示不限制
     */
    public List<Document> recallDocuments(String query, String vectorType, int topK) {
        if (StrUtil.isBlank(query)) {
            return List.of();
        }
        // 召回时不限制相似度，只按语义召回
        SearchRequest.Builder builder = SearchRequest.builder().query(query).topK(topK > 0 ? topK : 5).similarityThreshold(0.0);
        Optional.ofNullable(StrUtil.trimToNull(vectorType)).ifPresent(type -> builder.filterExpression("vectorType == '" + type + "'"));
        // 召回
        List<Document> documents = nl2SqlVectorStore.similaritySearch(builder.build());
        return Optional.ofNullable(documents).orElse(List.of());
    }

    /**
     * 把一张表拼成便于语义检索的文本：表名、表注释、字段类型、主键与外键。
     */
    private Document buildTableDocument(String table) {
        String name = table.toUpperCase(Locale.ROOT);
        String tableComment = StrUtil.nullToEmpty(jdbcTemplate.queryForObject(
                "select remarks from information_schema.tables where table_schema = ? and table_name = ?",
                String.class, SCHEMA_PUBLIC, name));

        List<Map<String, Object>> columns = jdbcTemplate.queryForList("""
                select column_name, data_type, character_maximum_length, numeric_precision, numeric_scale, is_nullable, remarks
                from information_schema.columns
                where table_schema = ? and table_name = ?
                order by ordinal_position
                """, SCHEMA_PUBLIC, name);

        List<String> primaryKeys = jdbcTemplate.queryForList("""
                select column_name from information_schema.index_columns
                where table_name = ? and index_name in (
                    select index_name from information_schema.indexes
                    where table_name = ? and index_type_name = 'PRIMARY KEY')
                order by ordinal_position
                """, String.class, name, name);

        // 外键映射：列名 -> users.id 这样的可读描述；用 JDBC 元数据读取，避免依赖某个数据库的 information_schema
        Map<String, String> referenceMap = importedKeys(name);

        StringBuilder text = new StringBuilder();
        text.append("表 ").append(name.toLowerCase(Locale.ROOT));
        if (StrUtil.isNotBlank(tableComment)) {
            text.append("（").append(tableComment).append("）");
        }
        text.append("\n列：\n");
        for (Map<String, Object> column : columns) {
            String columnName = String.valueOf(column.get("COLUMN_NAME"));
            text.append("- ").append(columnName.toLowerCase(Locale.ROOT)).append(" ").append(formatType(column));
            if (primaryKeys.contains(columnName)) {
                text.append("，主键");
            }
            if ("NO".equals(column.get("IS_NULLABLE"))) {
                text.append("，非空");
            }
            if (referenceMap.containsKey(columnName)) {
                text.append("，外键 -> ").append(referenceMap.get(columnName).toLowerCase(Locale.ROOT));
            }
            String columnComment = StrUtil.nullToEmpty((String) column.get("REMARKS"));
            if (StrUtil.isNotBlank(columnComment)) {
                text.append("：").append(columnComment);
            }
            text.append("\n");
        }

        log.info("表结构文档：\n{}", text);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("vectorType", TYPE_SCHEMA);
        metadata.put("tableName", name.toLowerCase(Locale.ROOT));
        metadata.put("columns", columns.stream().map(column -> column.get("COLUMN_NAME")).toList());

        return Document.builder()
                .id("schema:" + name.toLowerCase(Locale.ROOT))
                .text(text.toString())
                .metadata(metadata)
                .build();
    }

    private Map<String, String> importedKeys(String table) {
        return jdbcTemplate.execute((ConnectionCallback<Map<String, String>>) connection -> {
            Map<String, String> references = new LinkedHashMap<>();
            try (ResultSet keys = connection.getMetaData().getImportedKeys(connection.getCatalog(), SCHEMA_PUBLIC, table)) {
                while (keys.next()) {
                    references.put(keys.getString("FKCOLUMN_NAME"), keys.getString("PKTABLE_NAME") + "." + keys.getString("PKCOLUMN_NAME"));
                }
            }
            return references;
        });
    }

    private String formatType(Map<String, Object> column) {
        String type = String.valueOf(column.get("DATA_TYPE"));
        Object length = column.get("CHARACTER_MAXIMUM_LENGTH");
        Object precision = column.get("NUMERIC_PRECISION");
        Object scale = column.get("NUMERIC_SCALE");
        if (type.contains("CHAR") && length != null) {
            return type + "(" + length + ")";
        }
        if ((type.contains("NUMERIC") || type.contains("DECIMAL")) && precision != null && scale != null) {
            return type + "(" + precision + "," + scale + ")";
        }
        return type;
    }
}
