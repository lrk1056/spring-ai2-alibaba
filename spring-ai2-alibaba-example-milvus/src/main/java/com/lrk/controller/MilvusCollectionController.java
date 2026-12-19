package com.lrk.controller;

import com.lrk.dto.CollectionRequest;
import com.lrk.dto.CollectionSchemaView;
import com.lrk.service.MilvusCollectionService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Collection 级别的建表、查 Schema、删表接口。
 *
 * <p>与文档接口的分工：这里改的是“表结构”，{@code /milvus/documents} 改的是“表里的数据”。</p>
 */
@RestController
@RequestMapping("/milvus/collection")
public class MilvusCollectionController {

    private final MilvusCollectionService collectionService;

    public MilvusCollectionController(MilvusCollectionService collectionService) {
        this.collectionService = collectionService;
    }

    /**
     * 查看当前集合的 Schema、索引与 load 状态；集合不存在时 exists=false。
     *
     * @return 字段定义、索引定义、是否已加载
     */
    @GetMapping("/schema")
    public CollectionSchemaView schema() {
        return collectionService.describe();
    }

    /**
     * 显式创建集合：按 doc_id / content / metadata / embedding 建表，
     * 同时创建向量索引并 load。
     *
     * @param request 维度、索引类型、度量方式与 nlist；均可省略，使用配置默认值
     * @return 创建后的 Schema
     */
    @PostMapping
    public CollectionSchemaView create(@RequestBody(required = false) CollectionRequest request) {
        return collectionService.create(request == null
                ? new CollectionRequest(null, null, null, null)
                : request);
    }

    /**
     * 删除集合（删表）：数据、索引与 Schema 一并删除，操作不可恢复。
     *
     * @return 被删除的集合名
     */
    @DeleteMapping
    public Map<String, Object> drop() {
        collectionService.drop();
        return Map.of("dropped", true);
    }
}
