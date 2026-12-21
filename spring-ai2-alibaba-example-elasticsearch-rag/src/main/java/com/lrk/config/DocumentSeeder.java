package com.lrk.config;

import com.lrk.service.DocumentService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 启动时向 ES 索引写入课程语料（仅当索引为空时），参考官方 DocumentInit 的写法。
 *
 * <p>语料围绕「混合检索」本身，保证 BM25 / kNN / HyDE 每种检索模式都能命中演示。</p>
 */
@Slf4j
@Component
public class DocumentSeeder implements ApplicationRunner {

    private final DocumentService documentService;

    /**
     * 构造器注入文档服务（语料写入与计数都经由它，与业务接口同一条链路）。
     *
     * @param documentService 文档 CRUD 服务
     */
    public DocumentSeeder(DocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * 应用启动完成后执行：索引为空时写入课程语料。
     *
     * <p>语料设计思路：六个主题分别对应本课的六个知识点
     * （混合检索 / RRF / ES retriever / HyDE / Rerank / spring-ai-alibaba 装配），
     * 每篇 metadata 带 category 与 keyword——category 供分类过滤演示，
     * keyword 保证 BM25 路有强关键词可命中，正文语义供 kNN 路命中。</p>
     *
     * @param args 启动参数（未使用）
     */
    @Override
    public void run(ApplicationArguments args) {
        List<Map.Entry<String, Map<String, Object>>> seeds = List.of(
                Map.entry("""
                        混合检索（Hybrid Search）是把关键词检索（BM25）与向量检索（kNN）结合的检索策略。
                        BM25 擅长精确匹配专有名词、代码、型号等弱语义但强关键词的内容；
                        kNN 擅长理解同义改写与跨语言问法。二者互补，单独使用任何一路都有明显盲区。
                        """, Map.of("category", "hybrid", "keyword", "混合检索 BM25 kNN 互补 盲区")),
                Map.entry("""
                        RRF（Reciprocal Rank Fusion，倒数排名融合）是合并多路检索结果的标准算法。
                        每篇文档在每一路结果里的贡献是 1 / (rank_constant + rank)，把各路得分相加后重新排序。
                        它只看排名不看原始分值，因此不需要把 BM25 分数与余弦相似度换算到同一量纲。
                        """, Map.of("category", "rrf", "keyword", "RRF 倒数排名融合 rank_constant")),
                Map.entry("""
                        Elasticsearch 8 的混合检索通过 retriever 实现：把 standard（BM25）查询与 knn 查询
                        放进同一个 RRF retriever，一次请求同时返回两路召回的融合结果。
                        knn 路需要 dense_vector 字段与查询向量，BM25 路直接走倒排索引，无需任何向量化。
                        """, Map.of("category", "elasticsearch", "keyword", "Elasticsearch 8 retriever standard knn RRF")),
                Map.entry("""
                        HyDE（Hypothetical Document Embeddings）先让大模型根据用户问题生成一段假设性答案，
                        再用这段假设答案的向量去检索真实文档。它解决了「问题短、文档长」时
                        问题向量与文档向量语义不对齐的问题，代价是每次检索多一次模型调用。
                        """, Map.of("category", "hyde", "keyword", "HyDE 假设性文档 假设答案 语义对齐")),
                Map.entry("""
                        精排（Rerank）位于混合检索之后：用交叉编码模型（如 gte-rerank）把「问题 + 候选文档」
                        成对打分，按相关性重排候选集。粗排追求快与全，精排追求准，
                        通常对 top 10~50 的候选集做精排，再取前几条进入提示词。
                        """, Map.of("category", "rerank", "keyword", "精排 Rerank 交叉编码 gte-rerank 候选集")),
                Map.entry("""
                        Spring AI Alibaba 提供 spring-ai-alibaba-autoconfigure-rag-elasticsearch 模块，
                        配置 spring.ai.alibaba.rag.elasticsearch.* 即可自动装配 HybridElasticsearchRetriever、
                        HyDeRetriever 与 HyDeTransformer，无需手写任何 Bean；
                        也可以按 rag-component-example 的组件模式手动装配，自由度更高。
                        """, Map.of("category", "spring-ai", "keyword", "spring-ai-alibaba autoconfigure HybridElasticsearchRetriever"))
        );

        // 幂等保护：只在空索引时写入，避免每次重启重复导入
        if (documentService.countDocuments() > 0) {
            log.info("索引已有 {} 篇文档，跳过课程语料写入", documentService.countDocuments());
            return;
        }

        // 逐篇写入（VectorStore.add 内部会先调 embedding 再写 ES）
        seeds.forEach(seed -> documentService.addDocument(seed.getKey(), seed.getValue()));
        log.info("已写入 {} 篇课程语料", seeds.size());
    }
}
