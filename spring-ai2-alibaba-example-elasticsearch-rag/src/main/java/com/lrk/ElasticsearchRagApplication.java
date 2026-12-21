package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程18：Elasticsearch 混合检索 RAG。
 *
 * 演示三种检索模式：</p>
 * <ul>
 *   <li>autoconfigure：spring.ai.alibaba.rag.elasticsearch.* 一段配置拿到 HybridElasticsearchRetriever</li>
 *   <li>component：手动装配 HybridElasticsearchRetriever + HybridSearchAdvisor（kNN + BM25 + RRF + Rerank）</li>
 *   <li>hyde：HyDE 假设性文档检索</li>
 * </ul>
 */
@SpringBootApplication
public class ElasticsearchRagApplication {

    public static void main(String[] args) {
        SpringApplication.run(ElasticsearchRagApplication.class, args);
    }
}
