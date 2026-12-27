package com.lrk.agent.auditor.config;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.flow.agent.SequentialAgent;
import com.lrk.agent.auditor.hook.CriticAgentHook;
import com.lrk.agent.auditor.hook.ReviserAgentHook;
import com.lrk.agent.auditor.tool.WebSearchTool;

import java.util.List;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程28：LLM Auditor 配置。
 * <p>
 * 顺序编排两个子 Agent：
 * 1）critic_agent：逐条核验答案中的事实主张（可调用 web_search 联网搜索）；
 * 2）reviser_agent：根据审校发现，对答案做最小化修订。
 */
@Configuration
@Slf4j
public class AuditorAgentConfig {

    /**
     * 事实核查员：逐条核验答案中的事实主张。
     */
    @Bean
    public ReactAgent criticAgent(ChatModel chatModel, WebSearchTool webSearchTool) {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(webSearchTool)
                .build()
                .getToolCallbacks();
        log.info("[Auditor] 初始化 critic_agent，注册工具数量：{}", tools.length);
        return ReactAgent.builder()
                .name("critic_agent")
                .description("事实核查员：逐条核验答案中的事实主张")
                .instruction("""
                        你是一名严谨的事实核查员（critic）。用户会给你一段「问题 + 待审校答案」，你需要逐条核验答案中的事实主张。
                        
                        工作步骤：
                        1. 先拆解答案中的关键事实主张（claim），每条单独列出。
                        2. 对每条主张，判断是否需要联网验证；需要时调用 web_search 工具检索证据。
                        3. 逐条给出判决，只能从以下五项中选择：准确、不准确、有争议、不支持、不适用。
                        4. 每条主张都要说明理由与支撑证据（若有搜索结果请附上来源链接）。
                        5. 最后给出整体评估（准确/不准确/有争议）。
                        
                        输出格式（Markdown）：
                        - 主张：…… / 判决：…… / 理由：…… / 证据：……
                        - ……（逐条列出）
                        - 整体结论：……
                        
                        注意：如果 web_search 返回未配置密钥或搜索失败，请基于已有知识判断并注明「未联网核验」。
                        """)
                .model(chatModel)
                .tools(tools)
                .hooks(new CriticAgentHook())   // Agent 钩子
                .outputKey("critic_agent_output")   // 输出键
                .enableLogging(true)
                .build();
    }

    /**
     * 答案修订员：根据核查发现修订原答案。
     */
    @Bean
    public ReactAgent reviserAgent(ChatModel chatModel) {
        log.info("[Auditor] 初始化 reviser_agent");
        return ReactAgent.builder()
                .name("reviser_agent")
                .description("答案修订员：根据核查发现修订原答案")
                .instruction("""
                        你是一名答案修订员（reviser）。用户会给你「问题 + 原始答案 + 事实核查发现」，你需要据此修订答案。
                        
                        工作要求：
                        1. 只做最小化修订：保留原答案中准确的部分，修正不准确或有争议的部分。
                        2. 修订后的答案应直接回答用户问题，使用中文，简洁清晰。
                        3. 不要输出核查过程，也不要输出 ---END-OF-EDIT--- 之类的约定标记。
                        """)
                .model(chatModel)
                .hooks(new ReviserAgentHook())
                .outputKey("reviser_agent_output")
                .enableLogging(true)
                .build();
    }

    /**
     * 顺序 Agent：先 critic 后 reviser。
     */
    @Bean
    public SequentialAgent auditorAgent(ReactAgent criticAgent, ReactAgent reviserAgent) {
        log.info("[Auditor] 初始化审计流水线 llm_auditor（critic_agent -> reviser_agent）");
        return SequentialAgent.builder()
                .name("llm_auditor")
                .description("评估 LLM 生成的答案，核验事实并修订答案以确保与真实世界保持一致")
                .subAgents(List.of(criticAgent, reviserAgent))  // 子 Agent 列表
                .build();
    }
}
