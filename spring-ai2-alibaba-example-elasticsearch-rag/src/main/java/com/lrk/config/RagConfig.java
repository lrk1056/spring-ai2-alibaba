package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

import java.util.Objects;

/**
 * 课程18：RAG 问答装配（kNN 基线链路）+ 模型调用日志。
 *
 * <p>链路分工：</p>
 * <ol>
 *   <li>chatClientBuilder —— 覆盖 Spring AI 自动配置的共享 Builder（prototype），挂上
 *       SimpleLoggerAdvisor：HyDeTransformer / MultiQueryExpander / 查询改写器等 「内部组件」的 LLM 调用都经由它，请求与响应全部打印到日志；</li>
 *   <li>ragChatClient —— QuestionAnswerAdvisor 走 ElasticsearchVectorStore（纯 kNN），
 *       作为混合检索的对照基线；同样挂日志 Advisor，能看到注入检索文档后的最终提示词；</li>
 *   <li>HybridElasticsearchRetriever / HyDeRetriever / HyDeTransformer —— 由
 *       spring-ai-alibaba-autoconfigure-rag-elasticsearch 自动装配（autoconfigure 模式），
 *       Controller 直接注入；其中 HyDeTransformer 内部用的正是上面的共享 Builder。</li>
 * </ol>
 *
 * <p>关键点：Advisor 只作用于它挂载的那条 ChatClient 调用链。
 * HyDE、多查询扩展这类组件内部是「拿 Builder 自己 build 客户端再调模型」，
 * 所以想看到它们的请求/响应，必须把日志 Advisor 挂到共享 Builder 上，
 * 而不是只挂在某个具体的 ChatClient 上。</p>
 */
@Configuration
public class RagConfig {

    /**
     * 系统提示词：RAG 的「行为约束」层，和检索到的资料共同决定答案。
     *
     * <p>设计要点：① 限定只依据【参考资料】回答，抑制模型幻觉；
     * ② 检索为空时明确「拒答话术」，避免硬编；③ 要求标注 [1] 式引用序号，
     * 与 context() 拼接的参考资料编号对应，便于核对答案来源。</p>
     */
    public static final String SYSTEM_PROMPT = """
            你是「Spring AI Alibaba + Elasticsearch 课程资料」问答助手，服务对象是正在学习混合检索与 RAG 的开发者。
            
            回答规则：
            1. 只依据【参考资料】回答，不要使用资料之外的知识补充事实。
            2. 如果参考资料没有覆盖问题，直接说“知识库中没有相关资料”，并建议用户先补充文档；不要编造。
            3. 先给一句结论，再用 2-4 条要点解释；引用资料时在句末标注序号，例如 [1]。
            4. 用中文回答，术语保留英文原名（如 BM25、kNN、RRF、HyDE、Rerank）。
            5. 如果问题与资料无关，简短说明本助手只负责课程资料问答。
            """;

    /**
     * 共享 ChatClient.Builder：本工程所有「经 Builder 构建的模型调用」都带请求/响应日志。
     *
     * <p>谁会用它：</p>
     * <ul>
     *   <li>autoconfigure 装配的 HyDeTransformer —— HyDE 生成「假设性文档」的那次 LLM 调用；</li>
     *   <li>component 模式的 MultiQueryExpander / RewriteQueryTransformer 等改写与扩展组件；</li>
     *   <li>Controller 里 hydeStream / componentStream 用它 build 的问答客户端。</li>
     * </ul>
     *
     * <p>prototype 作用域与 Spring AI 自动配置保持一致（Builder 是可变对象，
     * 每个注入点拿独立实例，避免 defaultSystem/defaultAdvisors 互相污染）；
     * 自动配置侧是 @ConditionalOnMissingBean，这里定义后自动配置退让。</p>
     *
     * @param chatModel DashScope 聊天模型（qwen-plus）
     * @return 挂了 SimpleLoggerAdvisor 的共享 Builder
     */
    @Bean
    @Scope("prototype")
    public ChatClient.Builder chatClientBuilder(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SimpleLoggerAdvisor.builder()
                        .requestToString(RagConfig::formatRequest)
                        .responseToString(RagConfig::formatResponse)
                        // order 取大值 → 排在 Advisor 链最内层（最靠近模型）：
                        // QuestionAnswerAdvisor(order=0) 注入完检索文档后，记录到的才是最终提示词
                        .order(100)
                        .build());
    }

    /**
     * kNN 基线问答 ChatClient：QuestionAnswerAdvisor 在每次模型调用前自动检索 ES 并拼装提示词。
     *
     * <p>这是课程11同款链路，本课作为混合检索的对照基线：同一个问题在基线与混合检索下的
     * 答案质量差异，就是本课要演示的核心。直接从共享 Builder 构建，
     * 因此基线链路的请求/响应同样会被 SimpleLoggerAdvisor 记录。</p>
     *
     * @param chatClientBuilder 共享 Builder（prototype，本 Bean 拿到独立实例再追加默认配置）
     * @param vectorStore       向量库抽象（ElasticsearchVectorStore），Advisor 检索用它
     * @return 已挂载系统提示词、检索 Advisor 与日志 Advisor 的 ChatClient
     */
    @Bean
    public ChatClient ragChatClient(ChatClient.Builder chatClientBuilder, VectorStore vectorStore) {
        // QuestionAnswerAdvisor：调用模型前先按 user 消息做向量检索，把命中片段注入提示词
        QuestionAnswerAdvisor questionAnswerAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder()
                        .topK(4)
                        // COSINE 相似度阈值；过低会引入无关片段，过高可能召回为空
                        .similarityThreshold(0.35)
                        .build())
                .build();

        return chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(questionAnswerAdvisor)
                .build();
    }

    /**
     * SimpleLoggerAdvisor 的请求格式化：按「[角色] 内容」逐行打印完整提示词，
     * 比默认的 ChatClientRequest.toString() 更易读。
     *
     * @param request Advisor 链传递到本 Advisor 时的请求（order=100 → 已含检索注入后的最终提示词）
     * @return 日志文本
     */
    private static String formatRequest(ChatClientRequest request) {
        if (request == null || request.prompt() == null) {
            return "\n===== 模型调用请求 =====\n(null)";
        }
        StringBuilder sb = new StringBuilder("\n===== 模型调用请求 =====");
        for (Message message : request.prompt().getInstructions()) {
            sb.append('\n').append('[').append(message.getMessageType()).append("] ")
                    .append(message.getText());
        }
        return sb.toString();
    }

    /**
     * SimpleLoggerAdvisor 的响应格式化：打印模型文本输出；
     * token 用量、finishReason 等结构化字段如需查看可改回默认的 ChatResponse::toString。
     *
     * @param response 模型返回（流式调用时为聚合后的完整响应）
     * @return 日志文本
     */
    private static String formatResponse(ChatResponse response) {
        String text = response == null || response.getResult() == null
                ? ""
                : Objects.toString(response.getResult().getOutput().getText(), "");
        return "\n===== 模型调用响应 =====\n" + text;
    }
}
