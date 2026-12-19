package com.lrk.controller;

import com.lrk.dto.DocumentRequest;
import com.lrk.dto.DocumentView;
import com.lrk.dto.PageResult;
import com.lrk.service.MilvusDocumentService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Milvus Collection 文档 CRUD 与相似度检索接口。
 */
@RestController
@RequestMapping("/milvus")
public class MilvusDocumentController {

    private final MilvusDocumentService documentService;

    public MilvusDocumentController(MilvusDocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * 新增一条文档：正文生成 embedding 后写入 Milvus，metadata 以 JSON 存储。
     *
     * @param request id 可省略（自动生成 UUID）；content 必填；metadata 为业务元数据
     * @return 写入后从 Milvus 查回的文档，包含实际 ID 与 createdAt
     */
    @PostMapping("/documents")
    public DocumentView add(@RequestBody DocumentRequest request) {
        return documentService.add(request);
    }

    /**
     * 分页列出集合内文档。
     *
     * <p>Milvus 的 query 不支持 ORDER BY，服务层先按 metadata.createdAt 倒序再分页。</p>
     *
     * @param limit  每页条数，默认 20，最大 100
     * @param offset 起始偏移量，默认 0
     * @return 当前页文档、总数与分页参数
     */
    @GetMapping("/documents")
    public PageResult<DocumentView> list(@RequestParam(defaultValue = "20") int limit,
                                         @RequestParam(defaultValue = "0") int offset) {
        return documentService.list(limit, offset);
    }

    /**
     * 按主键查询单条文档：走 Milvus 原生 query（STRONG 一致性），不经过向量检索。
     *
     * @param id 文档 ID
     * @return 文档正文与元数据；不存在时返回 404
     */
    @GetMapping("/documents/{id}")
    public DocumentView get(@PathVariable String id) {
        return documentService.get(id);
    }

    /**
     * 修改文档内容与元数据。
     *
     * <p>使用 Milvus 原生 upsert 覆盖同一主键，并重新生成 embedding；
     * 不会出现 delete + add 的中间空窗。</p>
     *
     * @param id      文档 ID
     * @param request 新的正文与 metadata
     * @return 修改后从 Milvus 查回的文档；不存在时返回 404
     */
    @PutMapping("/documents/{id}")
    public DocumentView update(@PathVariable String id, @RequestBody DocumentRequest request) {
        return documentService.update(id, request);
    }

    /**
     * 删除单条文档：删除后用 STRONG 一致性查询确认已不可见。
     *
     * @param id 文档 ID
     * @return 被删除的文档 ID
     */
    @DeleteMapping("/documents/{id}")
    public Map<String, Object> delete(@PathVariable String id) {
        documentService.delete(id);
        return Map.of("deleted", id);
    }

    /**
     * 清空集合内的全部文档，保留 Collection、Schema 与索引结构。
     *
     * @return 实际删除的文档数量
     */
    @DeleteMapping("/documents")
    public Map<String, Object> clear() {
        int deleted = documentService.clear();
        return Map.of("deletedCount", deleted);
    }

    /**
     * 相似度检索：只做向量召回，不调用大模型。
     *
     * @param query     检索问题，会先转成 embedding
     * @param topK      最多返回条数，默认 4
     * @param threshold 相似度阈值，低于该值的片段会被丢弃，默认 0.3
     * @return 命中的文档片段，按相似度从高到低排列，score 为余弦相似度
     */
    @GetMapping("/search")
    public List<DocumentView> search(@RequestParam String query,
                                     @RequestParam(defaultValue = "4") int topK,
                                     @RequestParam(defaultValue = "0.3") double threshold) {
        return documentService.search(query, topK, threshold);
    }

    /**
     * 预置课程演示文档（固定 ID，重复调用只补齐缺失部分）。
     *
     * @return 本次新增条数与当前集合文档总数
     */
    @PostMapping("/documents/seed")
    public Map<String, Object> seed() {
        int added = documentService.seed();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("added", added);
        result.put("total", documentService.stats().get("documentCount"));
        return result;
    }

    /**
     * 集合运行信息：库名、集合名、向量维度、索引类型、度量方式与文档数量，供前端概览展示。
     *
     * @return 集合统计信息
     */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return documentService.stats();
    }
}
