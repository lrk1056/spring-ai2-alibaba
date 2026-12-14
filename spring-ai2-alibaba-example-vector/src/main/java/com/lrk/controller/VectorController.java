package com.lrk.controller;

import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 课程9：向量与文本相似度演示接口。
 *
 * <p>内存版与 Redis 版都是 VectorStore 类型，因此统一用 {@code @Resource(name=...)} 按 Bean 名称注入：
 * simpleVectorStore 由本项目 VectorConfig 显式声明；vectorStore 由 Spring AI 的
 * RedisVectorStoreAutoConfiguration 自动装配（2.1.0 源码中 @Bean 方法名为 vectorStore）。</p>
 */
@Slf4j
@RestController
@RequestMapping("/vector")
public class VectorController {

    /** 内存向量库（SimpleVectorStore）：演示用，进程重启即丢失数据 */
    @Resource(name = "simpleVectorStore")
    private VectorStore simpleVectorStore;

    /** Redis 向量库（RedisVectorStore）：自动配置的 Bean，源码确认名称为 vectorStore */
    @Resource(name = "vectorStore")
    private VectorStore redisVectorStore;

    /** DashScope 嵌入模型：文本转向量，以及手动计算余弦相似度都依赖它 */
    @Resource
    private EmbeddingModel embeddingModel;

    /** 演示语料：5 条中文文档，覆盖 Spring AI、通义千问、向量库与相似度主题 */
    private static final List<Document> DEMO_DOCUMENTS = List.of(
            new Document("Spring AI 让 Java 应用集成 AI 更容易", Map.of("source", "demo", "no", 1)),
            new Document("Spring AI Alibaba 是阿里云推出的 Spring AI 实现", Map.of("source", "demo", "no", 2)),
            new Document("通义千问是大模型，可以聊天也可以生成文本", Map.of("source", "demo", "no", 3)),
            new Document("向量数据库用于存储和检索文本的嵌入向量", Map.of("source", "demo", "no", 4)),
            new Document("余弦相似度可以衡量两个向量的方向接近程度", Map.of("source", "demo", "no", 5))
    );

    /**
     * 写入演示文档到内存向量库。
     *
     * @return 实际写入的文档条数（VectorStore.add 在 2.1.0 返回 void，需自行计数）
     */
    @PostMapping("/add")
    public int addToMemory() {
        simpleVectorStore.add(DEMO_DOCUMENTS);
        log.info("已写入 {} 条文档到内存向量库", DEMO_DOCUMENTS.size());
        return DEMO_DOCUMENTS.size();
    }

    /**
     * 内存向量库相似度检索：query 先经 EmbeddingModel 转为向量，再由 VectorStore 召回 topK 条。
     *
     * @param query 查询文本
     * @param topK  返回条数，默认 5
     * @return 文档文本、相关度得分与元数据
     */
    @GetMapping("/search")
    public List<JSONObject> searchMemory(@RequestParam String query,
                                         @RequestParam(defaultValue = "5") int topK) {
        List<Document> documents = simpleVectorStore.similaritySearch(
                SearchRequest.builder().query(query).topK(topK).build());
        log.info("内存向量库检索 query={}, topK={}, 命中={} 条", query, topK, documents.size());
        return toResults(documents);
    }

    /**
     * 手动计算两段文本的余弦相似度：直接调用 EmbeddingModel.embed 得到两个向量再算夹角余弦。
     * 这是验证 Embedding 语义效果最直观的方式，不依赖任何向量库。
     *
     * @param text1 文本一
     * @param text2 文本二
     * @return 余弦相似度，范围 [-1, 1]，越接近 1 表示语义方向越一致
     */
    @GetMapping("/similarity")
    public double similarity(@RequestParam String text1, @RequestParam String text2) {
        float[] v1 = embeddingModel.embed(text1);
        float[] v2 = embeddingModel.embed(text2);
        double score = cosineSimilarity(v1, v2);
        log.info("余弦相似度 text1={}, text2={}, score={}", text1, text2, score);
        return score;
    }

    /**
     * 写入同样的演示文档到 Redis 向量库（需 Redis Stack / RediSearch 支持向量索引）。
     *
     * @return 实际写入的文档条数
     */
    @PostMapping("/redis/add")
    public int addToRedis() {
        redisVectorStore.add(DEMO_DOCUMENTS);
        log.info("已写入 {} 条文档到 Redis 向量库", DEMO_DOCUMENTS.size());
        return DEMO_DOCUMENTS.size();
    }

    /**
     * Redis 向量库相似度检索，接口语义与内存版完全一致，便于对照两种存储。
     *
     * @param query 查询文本
     * @param topK  返回条数，默认 5
     * @return 文档文本、相关度得分与元数据
     */
    @GetMapping("/redis/search")
    public List<JSONObject> searchRedis(@RequestParam String query,
                                        @RequestParam(defaultValue = "5") int topK) {
        List<Document> documents = redisVectorStore.similaritySearch(
                SearchRequest.builder().query(query).topK(topK).build());
        log.info("Redis 向量库检索 query={}, topK={}, 命中={} 条", query, topK, documents.size());
        return toResults(documents);
    }

    /** 把 Document 转成前端友好的 JSON 对象；getScore() 为 2.1.0 中可空字段 */
    private List<JSONObject> toResults(List<Document> documents) {
        List<JSONObject> results = new ArrayList<>();
        if (documents == null) {
            return results;
        }
        for (Document document : documents) {
            JSONObject item = new JSONObject();
            item.put("text", document.getText());
            item.put("score", document.getScore());
            item.put("metadata", document.getMetadata());
            results.add(item);
        }
        return results;
    }

    /** 余弦相似度 = 点积 / (向量1模长 * 向量2模长)，用 double 累加降低 float 精度损失 */
    private static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("向量不能为 null");
        }
        if (a.length != b.length) {
            throw new IllegalArgumentException("向量维度不一致：" + a.length + " vs " + b.length);
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
