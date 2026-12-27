package com.lrk.agent.graph.config;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.KeyStrategyFactory;
import com.alibaba.cloud.ai.graph.KeyStrategyFactoryBuilder;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

import static com.alibaba.cloud.ai.graph.StateGraph.END;
import static com.alibaba.cloud.ai.graph.StateGraph.START;

/**
 * 课程27：自建 StateGraph 工作流。
 * <p>
 * 流程：提纲（outline）→ 初稿（draft）→ 审校（review）→ 条件边：PASS 结束，FAIL 进入修订（revise）→ 结束。
 * 编译成 CompiledGraph 后注册为 bean，Studio 的 GraphLoader 会自动发现它；
 * 同时可以通过 getGraph(GraphRepresentation.Type) 导出 Mermaid / PlantUML 流程图。
 */
@Configuration
@Slf4j
public class GraphWorkflowConfig {

    /** 图名称：Studio 的 /graphs/{graphName}/representation 使用的就是它 */
    public static final String WORKFLOW_NAME = "article_workflow";

    /** 自建工作流 StateGraph */
    @Bean
    public CompiledGraph articleWorkflowGraph(ChatModel chatModel) throws GraphStateException {
        ChatClient chatClient = ChatClient.create(chatModel);

        KeyStrategyFactory keyStrategyFactory = new KeyStrategyFactoryBuilder()
                .addPatternStrategy("input", new ReplaceStrategy())
                .addPatternStrategy("outline", new ReplaceStrategy())
                .addPatternStrategy("draft", new ReplaceStrategy())
                .addPatternStrategy("review", new ReplaceStrategy())
                .addPatternStrategy("answer", new ReplaceStrategy())
                .build();

        StateGraph graph = new StateGraph(WORKFLOW_NAME, keyStrategyFactory)
                .addNode("outline", AsyncNodeAction.node_async(state -> {
                    String topic = state.value("input").map(String::valueOf).orElse("");
                    String outline = chatClient.prompt()
                            .system("你是文章提纲助手，围绕主题输出 3 条要点，每行一条，不要多余解释。")
                            .user("主题：" + topic)
                            .call()
                            .content();
                    log.info("[Graph] outline 节点完成");
                    return Map.of("outline", outline == null ? "" : outline);
                }))
                .addNode("draft", AsyncNodeAction.node_async(state -> {
                    String topic = state.value("input").map(String::valueOf).orElse("");
                    String outline = state.value("outline").map(String::valueOf).orElse("");
                    String draft = chatClient.prompt()
                            .system("你是文章撰写助手，根据提纲写一段 200 字以内的中文短文，直接输出正文。")
                            .user("主题：" + topic + "\n提纲：\n" + outline)
                            .call()
                            .content();
                    log.info("[Graph] draft 节点完成");
                    return Map.of("draft", draft == null ? "" : draft);
                }))
                .addNode("review", AsyncNodeAction.node_async(state -> {
                    String draft = state.value("draft").map(String::valueOf).orElse("");
                    String review = chatClient.prompt()
                            .system("你是审校助手。文章通顺且扣题只回答 PASS；否则回答 FAIL 并给出具体修改建议。")
                            .user(draft)
                            .call()
                            .content();
                    String result = review == null ? "" : review.trim();
                    log.info("[Graph] review 节点完成：{}", result);
                    return Map.of("review", result);
                }))
                .addNode("revise", AsyncNodeAction.node_async(state -> {
                    String draft = state.value("draft").map(String::valueOf).orElse("");
                    String review = state.value("review").map(String::valueOf).orElse("");
                    String revised = chatClient.prompt()
                            .system("你是文章修订助手，按审校意见修订文章，直接输出修订后的正文。")
                            .user("原文：\n" + draft + "\n审校意见：\n" + review)
                            .call()
                            .content();
                    log.info("[Graph] revise 节点完成");
                    return Map.of("answer", revised == null ? "" : revised);
                }))
                .addEdge(START, "outline")
                .addEdge("outline", "draft")
                .addEdge("draft", "review")

                // 条件边：审校结果包含 PASS 直接结束，否则进入 revise 节点
                .addConditionalEdges("review",
                        AsyncEdgeAction.edge_async(state -> {
                            String review = state.value("review").map(String::valueOf).orElse("");
                            return review.toUpperCase().contains("PASS") ? "pass" : "revise";
                        }),
                        Map.of("pass", END, "revise", "revise"))
                .addEdge("revise", END);

        log.info("[Graph] 初始化自建工作流 StateGraph：{}", WORKFLOW_NAME);
        return graph.compile();
    }
}
