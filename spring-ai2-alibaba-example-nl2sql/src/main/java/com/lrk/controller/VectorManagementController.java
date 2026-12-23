package com.lrk.controller;

import com.lrk.model.EvidenceRequest;
import com.lrk.model.VectorSearchRequest;
import com.lrk.model.VectorDocument;
import com.lrk.model.VectorSearchResult;
import com.lrk.service.SchemaVectorService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 向量库管理接口：对应原项目 vector-management 模块，负责表结构入库、业务知识录入、检索与删除。
 */
@RestController
@RequestMapping("/nl2sql/vector")
public class VectorManagementController {

    @Resource
    private SchemaVectorService schemaVectorService;

    /** 当前库中的表，用于初始化时选择范围 */
    @GetMapping("/tables")
    public List<String> tables() {
        return schemaVectorService.listTables();
    }

    /** 当前已入库的文档（表结构 + 业务知识），页面用来展示状态与删除 */
    @GetMapping("/documents")
    public List<VectorDocument> documents(@RequestParam(required = false) String vectorType) {
        return schemaVectorService.listDocuments(vectorType);
    }

    /** 初始化表结构向量；tables 为空表示全部业务表，多个表名用逗号分隔 */
    @PostMapping("/init")
    public Map<String, Object> init(@RequestParam(required = false) List<String> tables) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tables", schemaVectorService.initSchema(tables));
        result.put("message", "表结构已写入向量库");
        return result;
    }

    /** 录入业务知识：指标口径、业务术语、枚举值、示例 SQL 等 */
    @PostMapping("/evidence")
    public Map<String, Object> addEvidence(@RequestBody List<EvidenceRequest> evidences) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("added", schemaVectorService.addEvidence(evidences));
        result.put("message", "业务知识已写入向量库");
        return result;
    }

    /** 语义检索，可按 vectorType=schema/evidence 过滤 */
    @PostMapping("/search")
    public List<VectorSearchResult> search(@RequestBody VectorSearchRequest request) {
        return schemaVectorService.search(request);
    }

    /** 按 id 删除文档，例如 schema:orders */
    @PostMapping("/delete")
    public Map<String, Object> delete(@RequestParam String id) {
        schemaVectorService.delete(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", id);
        return result;
    }
}
