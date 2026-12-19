package com.lrk.service;

import com.lrk.dto.CollectionRequest;
import com.lrk.dto.CollectionSchemaView;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.CollectionSchema;
import io.milvus.grpc.DataType;
import io.milvus.grpc.DescribeCollectionResponse;
import io.milvus.grpc.DescribeIndexResponse;
import io.milvus.grpc.FieldSchema;
import io.milvus.grpc.GetLoadStateResponse;
import io.milvus.grpc.IndexDescription;
import io.milvus.grpc.KeyValuePair;
import io.milvus.grpc.LoadState;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.RpcStatus;
import io.milvus.param.collection.CollectionSchemaParam;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.DescribeCollectionParam;
import io.milvus.param.collection.DropCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.GetLoadStateParam;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.collection.ReleaseCollectionParam;
import io.milvus.param.index.CreateIndexParam;
import io.milvus.param.index.DescribeIndexParam;
import io.milvus.param.index.DropIndexParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusVectorStoreProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Collection 级别的管理：查看 Schema、建表（创建集合 + 索引 + load）、删表。
 *
 * <p>正常启动时 {@code initialize-schema: true} 会自动创建集合；这里的接口用于课程演示
 * “显式建表”，以及在删表后重新建表。建表使用与 MilvusVectorStore 完全一致的 Schema：
 * doc_id / content / metadata / embedding。</p>
 */
@Service
public class MilvusCollectionService {

    private static final Logger log = LoggerFactory.getLogger(MilvusCollectionService.class);

    private final MilvusServiceClient milvusClient;
    private final MilvusVectorStoreProperties properties;

    public MilvusCollectionService(MilvusServiceClient milvusClient, MilvusVectorStoreProperties properties) {
        this.milvusClient = milvusClient;
        this.properties = properties;
    }

    /**
     * 查看当前配置集合的 Schema、索引与 load 状态。
     */
    public CollectionSchemaView describe() {
        if (!hasCollection()) {
            return new CollectionSchemaView(properties.getDatabaseName(), properties.getCollectionName(), false, false, List.of(), List.of(), "集合不存在，可点击“创建集合”生成 Schema");
        }

        R<DescribeCollectionResponse> response = milvusClient.describeCollection(
                DescribeCollectionParam.newBuilder()
                        .withDatabaseName(properties.getDatabaseName())
                        .withCollectionName(properties.getCollectionName())
                        .build());
        requireSuccess(response, "查询集合 Schema");

        // 字段列表
        CollectionSchema schema = response.getData().getSchema();
        List<CollectionSchemaView.FieldView> fields = new ArrayList<>();
        for (FieldSchema field : schema.getFieldsList()) {
            fields.add(new CollectionSchemaView.FieldView(
                    field.getName(),
                    field.getDataType().name(),
                    field.getIsPrimaryKey(),
                    toMap(field.getTypeParamsList())));
        }

        // 索引列表
        List<CollectionSchemaView.IndexView> indexes = new ArrayList<>();
        R<DescribeIndexResponse> indexResponse = milvusClient.describeIndex(
                DescribeIndexParam.newBuilder()
                        .withDatabaseName(properties.getDatabaseName())
                        .withCollectionName(properties.getCollectionName())
                        .build());

        if (indexResponse.getException() == null && indexResponse.getData() != null) {
            for (IndexDescription index : indexResponse.getData().getIndexDescriptionsList()) {
                Map<String, String> params = toMap(index.getParamsList());
                indexes.add(new CollectionSchemaView.IndexView(
                        index.getFieldName(),
                        index.getIndexName(),
                        params.getOrDefault("index_type", "—"),
                        params.getOrDefault("metric_type", "—"),
                        params));
            }
        }

        return new CollectionSchemaView(properties.getDatabaseName(), properties.getCollectionName(), true, isLoaded(), fields, indexes, "");
    }

    /**
     * 显式建表：创建集合、向量索引，并 load 到查询节点。
     */
    public CollectionSchemaView create(CollectionRequest request) {
        if (hasCollection()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "集合已存在：" + properties.getCollectionName() + "，如需重建请先删除");
        }

        int dimension = request.dimension() == null ? properties.getEmbeddingDimension() : request.dimension();
        if (dimension < 1 || dimension > 32768) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dimension 必须在 1～32768 之间");
        }

        IndexType indexType = parseIndexType(request.indexType());
        MetricType metricType = parseMetricType(request.metricType());
        int nlist = request.nlist() == null ? 128 : request.nlist();
        if (nlist < 1 || nlist > 65536) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "nlist 必须在 1～65536 之间");
        }

        CollectionSchemaParam schema = CollectionSchemaParam.newBuilder()
                .addFieldType(FieldType.newBuilder()
                        .withName(properties.getIdFieldName())
                        .withDataType(DataType.VarChar)
                        .withMaxLength(36)
                        .withPrimaryKey(true)
                        .withAutoID(false)
                        .build())
                .addFieldType(FieldType.newBuilder()
                        .withName(properties.getContentFieldName())
                        .withDataType(DataType.VarChar)
                        .withMaxLength(65535)
                        .build())
                .addFieldType(FieldType.newBuilder()
                        .withName(properties.getMetadataFieldName())
                        .withDataType(DataType.JSON)
                        .build())
                .addFieldType(FieldType.newBuilder()
                        .withName(properties.getEmbeddingFieldName())
                        .withDataType(DataType.FloatVector)
                        .withDimension(dimension)
                        .build())
                .build();

        R<RpcStatus> createResponse = milvusClient.createCollection(
                CreateCollectionParam.newBuilder()
                        .withDatabaseName(properties.getDatabaseName())
                        .withCollectionName(properties.getCollectionName())
                        .withSchema(schema)
                        .build());
        requireSuccess(createResponse, "创建集合");

        R<RpcStatus> indexResponse = milvusClient.createIndex(
                CreateIndexParam.newBuilder()
                        .withDatabaseName(properties.getDatabaseName())
                        .withCollectionName(properties.getCollectionName())
                        .withFieldName(properties.getEmbeddingFieldName())
                        .withIndexType(indexType)
                        .withMetricType(metricType)
                        .withExtraParam(extraParams(indexType, nlist))
                        .withSyncMode(true)
                        .build());
        requireSuccess(indexResponse, "创建向量索引");

        R<RpcStatus> loadResponse = milvusClient.loadCollection(
                LoadCollectionParam.newBuilder()
                        .withDatabaseName(properties.getDatabaseName())
                        .withCollectionName(properties.getCollectionName())
                        .build());
        requireSuccess(loadResponse, "加载集合");

        log.info("创建集合 {}，维度 {}，索引 {} / {}", properties.getCollectionName(), dimension, indexType, metricType);
        return describe();
    }

    /**
     * 删表：release → drop index → drop collection，数据与索引一并删除。
     */
    public void drop() {
        if (!hasCollection()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "集合不存在：" + properties.getCollectionName());
        }

        milvusClient.releaseCollection(ReleaseCollectionParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .build());

        milvusClient.dropIndex(DropIndexParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .build());

        R<RpcStatus> response = milvusClient.dropCollection(DropCollectionParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .build());
        requireSuccess(response, "删除集合");
        log.warn("已删除集合 {}", properties.getCollectionName());
    }

    // ------------------------------------------------------------------ 内部方法

    private boolean hasCollection() {
        R<Boolean> response = milvusClient.hasCollection(HasCollectionParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .build());
        return response.getException() == null && Boolean.TRUE.equals(response.getData());
    }

    private boolean isLoaded() {
        R<GetLoadStateResponse> response = milvusClient.getLoadState(GetLoadStateParam.newBuilder()
                .withDatabaseName(properties.getDatabaseName())
                .withCollectionName(properties.getCollectionName())
                .build());
        return response.getException() == null
                && response.getData() != null
                && response.getData().getState() == LoadState.LoadStateLoaded;
    }

    private static void requireSuccess(R<?> response, String action) {
        if (response.getException() != null) {
            throw new IllegalStateException(action + "失败: " + response.getMessage(), response.getException());
        }
    }

    private static Map<String, String> toMap(List<KeyValuePair> pairs) {
        Map<String, String> result = new LinkedHashMap<>();
        for (KeyValuePair pair : pairs) {
            result.put(pair.getKey(), pair.getValue());
        }
        return result;
    }

    private IndexType parseIndexType(String raw) {
        String name = StringUtils.hasText(raw) ? raw.trim().toUpperCase(Locale.ROOT) : properties.getIndexType().name();
        try {
            return IndexType.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不支持的索引类型: " + raw);
        }
    }

    private MetricType parseMetricType(String raw) {
        String name = StringUtils.hasText(raw) ? raw.trim().toUpperCase(Locale.ROOT) : properties.getMetricType().name();
        try {
            return MetricType.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不支持的度量方式: " + raw);
        }
    }

    /**
     * 不同索引的建索引参数不同：IVF 用 nlist，HNSW 用 M / efConstruction。
     */
    private static String extraParams(IndexType indexType, int nlist) {
        return switch (indexType) {
            case HNSW, HNSW_SQ, HNSW_PQ, HNSW_PRQ -> "{\"M\":16,\"efConstruction\":200}";
            case IVF_FLAT, IVF_SQ8, IVF_PQ -> "{\"nlist\":" + nlist + "}";
            default -> "{}";
        };
    }
}
