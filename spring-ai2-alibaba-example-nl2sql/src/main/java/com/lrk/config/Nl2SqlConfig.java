package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * NL2SQL 的基础 Bean：聊天客户端与内存向量库。
 */
@Configuration
public class Nl2SqlConfig {

    @Bean
    public ChatClient nl2SqlChatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel).build();
    }

    /**
     * 表结构与业务知识都存进内存向量库，
     * 示例重启后清空，需要重新调用 /nl2sql/vector/init。
     * 生产环境把 VectorStore 换成 Milvus / Redis / Elasticsearch 实现即可，其余代码不用改。
     */
    @Bean
    public VectorStore nl2SqlVectorStore(DashScopeEmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }

}
