package com.lrk.agent.graph.config;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.flow.agent.SequentialAgent;
import com.lrk.agent.graph.tools.WordCountTool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 课程27：ReactAgent / SequentialAgent 图导出示例。
 * <p>
 * 除了自建 StateGraph，Agent 框架里的 ReactAgent（ReAct 循环）、SequentialAgent（多 Agent 顺序编排）
 * 也都有内部 StateGraph，可以通过 getAndCompileGraph() 拿到 CompiledGraph 再导出 Mermaid。
 * 把这些 CompiledGraph 注册成 bean 后，Studio 的 /list-graphs 和 /graphs/{name}/representation 才能发现它们。
 */
@Configuration
@Slf4j
public class AgentGraphConfig {

    /** ReactAgent：带一个字数统计工具，用于演示 agent ↔ tools 循环的流程图 */
    @Bean
    public ReactAgent mermaidReactAgent(ChatModel chatModel, WordCountTool wordCountTool) {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(wordCountTool)
                .build()
                .getToolCallbacks();
        log.info("[Graph] 初始化 mermaid_react_agent，注册工具数量：{}", tools.length);
        return ReactAgent.builder()
                .name("mermaid_react_agent")
                .description("演示 ReAct 循环 Mermaid 导出的 Agent")
                .instruction("""
                        你是一个中文助手，需要统计文本字数时调用 word_count 工具。
                        回答简洁准确，并说明是否调用了工具。
                        """)
                .model(chatModel)
                .tools(tools)
                .enableLogging(true)
                .build();
    }

    /** 顺序编排的第一个子 Agent：列提纲 */
    @Bean
    public ReactAgent outlineAgent(ChatModel chatModel) {
        log.info("[Graph] 初始化 outline_agent");
        return ReactAgent.builder()
                .name("outline_agent")
                .description("列提纲助手")
                .instruction("根据用户主题输出 3 条提纲要点，每行一条。")
                .model(chatModel)
                .outputKey("outline_agent_output")
                .enableLogging(true)
                .build();
    }

    /** 顺序编排的第二个子 Agent：写短文 */
    @Bean
    public ReactAgent writerAgent(ChatModel chatModel) {
        log.info("[Graph] 初始化 writer_agent");
        return ReactAgent.builder()
                .name("writer_agent")
                .description("短文撰写助手")
                .instruction("根据提纲写一段 200 字以内的中文短文。")
                .model(chatModel)
                .outputKey("writer_agent_output")
                .enableLogging(true)
                .build();
    }

    /** SequentialAgent：outline_agent → writer_agent 顺序编排 */
    @Bean
    public SequentialAgent articleAgent(@Qualifier("outlineAgent") ReactAgent outlineAgent,
                                        @Qualifier("writerAgent") ReactAgent writerAgent) {
        log.info("[Graph] 初始化 article_agent（outline_agent -> writer_agent）");
        return SequentialAgent.builder()
                .name("article_agent")
                .description("先列提纲再写短文的顺序编排 Agent")
                .subAgents(List.of(outlineAgent, writerAgent))  // 顺序编排的子 Agent 列表
                .build();
    }

    /** 把 ReactAgent 的内部图注册为 CompiledGraph bean，供 Studio 与自定义接口导出 */
    @Bean
    public CompiledGraph mermaidReactAgentGraph(@Qualifier("mermaidReactAgent") ReactAgent mermaidReactAgent) {
        return mermaidReactAgent.getAndCompileGraph();
    }

    /** 把 SequentialAgent 的内部图注册为 CompiledGraph bean，供 Studio 与自定义接口导出 */
    @Bean
    public CompiledGraph articleAgentGraph(@Qualifier("articleAgent") SequentialAgent articleAgent) {
        return articleAgent.getAndCompileGraph();
    }
}
