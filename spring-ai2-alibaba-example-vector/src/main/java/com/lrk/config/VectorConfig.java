package com.lrk.config;

import jakarta.annotation.Resource;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程9：向量库配置。
 *
 * <p>RedisVectorStore 由 spring-ai-starter-vector-store-redis 自动装配（bean 名为 vectorStore，
 * 已核对 2.1.0 的 RedisVectorStoreAutoConfiguration#vectorStore 方法）；
 * 这里手动声明内存版 SimpleVectorStore，bean 名显式指定为 simpleVectorStore，
 * 便于 Controller 按名称注入，避免两个 VectorStore 类型 Bean 的歧义。</p>
 */
@Configuration
public class VectorConfig {

    @Resource
    private EmbeddingModel embeddingModel;

    /**
     * 内存版向量库：仅用于本地演示与测试，进程重启后数据丢失，不支持 upsert。
     * 官方定位 SimpleVectorStore 为测试/演示用途，2.1.0 中仍是正式坐标，未被移除或废弃。
     */
    @Bean(name = "simpleVectorStore")
    public SimpleVectorStore simpleVectorStore() {
        return SimpleVectorStore.builder(embeddingModel).build();
    }
}
