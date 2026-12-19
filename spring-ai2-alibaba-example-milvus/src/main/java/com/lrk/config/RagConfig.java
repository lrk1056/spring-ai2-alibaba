package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程11：RAG 问答装配。
 *
 * <p>一个 RAG 请求经过 ChatClient 时：</p>
 * <ol>
 *   <li>系统提示词约束角色与回答边界（只依据资料、资料不足要说明）；</li>
 *   <li>QuestionAnswerAdvisor 用用户问题去 Milvus 检索 topK 片段；</li>
 *   <li>检索结果被拼进提示词，再交给 DashScope 模型生成答案。</li>
 * </ol>
 */
@Configuration
public class RagConfig {

    /** 系统提示词：RAG 的「行为约束」层，和检索到的资料共同决定答案。 */
    public static final String SYSTEM_PROMPT = """
            你是「Spring AI + Milvus 课程资料」问答助手，服务对象是正在学习向量库与 RAG 的开发者。

            回答规则：
            1. 只依据【参考资料】回答，不要使用资料之外的知识补充事实。
            2. 如果参考资料没有覆盖问题，直接说“知识库中没有相关资料”，并建议用户先补充文档；不要编造。
            3. 先给一句结论，再用 2-4 条要点解释；引用资料时在句末标注序号，例如 [1]。
            4. 用中文回答，术语保留英文原名（如 Collection、Embedding、Advisor）。
            5. 如果问题与资料无关，简短说明本助手只负责课程资料问答。
            """;

    @Bean
    public ChatClient ragChatClient(DashScopeChatModel chatModel, VectorStore vectorStore) {
        QuestionAnswerAdvisor questionAnswerAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder()
                        .topK(4)
                        // COSINE 相似度阈值；过低会引入无关片段，过高可能召回为空
                        .similarityThreshold(0.35)
                        .build())
                .build();

        return ChatClient.builder(chatModel)
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(questionAnswerAdvisor)
                .build();
    }
}
