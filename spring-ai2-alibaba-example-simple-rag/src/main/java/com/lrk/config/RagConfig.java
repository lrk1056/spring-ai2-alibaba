package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * 课程13：RAG 的基础装配。
 *
 * <p>Simple RAG 只包含四步：解析文档 → 分块 → 写入向量库 → 检索并交给模型回答。</p>
 */
@Configuration
public class RagConfig {

    /** RAG 系统提示词：约束模型只依据检索到的资料回答。 */
    public static final String SYSTEM_PROMPT = """
            你是「Spring AI 2 + Redis Simple RAG」课程资料助手。

            回答规则：
            1. 只依据检索到的【参考资料】回答，不要补充资料之外的事实。
            2. 资料不足时直接说明“知识库中没有足够资料”，并建议先加载课程文档。
            3. 先给结论，再用 2-4 条要点解释；引用资料时标注来源文件名。
            4. 用中文回答，专有名词保留英文原名。
            """;

    /**
     * RAG 专用的 ChatClient。
     *
     * <p>检索由每次请求动态传入的 QuestionAnswerAdvisor 完成，
     * 因此这里只固定系统提示词和模型。</p>
     */
    @Bean
    public ChatClient simpleRagChatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultSystem(SYSTEM_PROMPT)
                .build();
    }

    /**
     * 文本分块器：约 400 tokens 一块，保留 50 tokens 重叠，避免跨块语义被切断。
     */
    @Bean
    public TokenTextSplitter tokenTextSplitter() {
        return TokenTextSplitter.builder()
                .withChunkSize(400)
                .withChunkOverlap(50)
                .withMinChunkSizeChars(100)
                .withMinChunkLengthToEmbed(10)
                .withMaxNumChunks(10_000)
                .withKeepSeparator(true)
                .build();
    }

    /**
     * 自定义 Embedding 分批策略。
     *
     * <p>百炼 text-embedding-v3/v4 单次最多接受 10 条文本。一篇文档分块后可能远超 10 条，
     * 直接一次性 add 会触发 400；这里强制每 10 个 Document 调用一次 Embedding 接口。</p>
     */
    @Bean
    public BatchingStrategy embeddingBatchingStrategy() {
        return documents -> {
            List<List<org.springframework.ai.document.Document>> batches = new ArrayList<>();
            for (int i = 0; i < documents.size(); i += 10) {
                batches.add(documents.subList(i, Math.min(i + 10, documents.size())));
            }
            return batches;
        };
    }
}
