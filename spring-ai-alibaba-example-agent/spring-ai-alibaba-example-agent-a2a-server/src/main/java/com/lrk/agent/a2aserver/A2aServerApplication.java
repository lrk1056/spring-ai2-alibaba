package com.lrk.agent.a2aserver;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.Agent;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 课程30 启动类：A2A 服务端示例。
 * <p>
 * 暴露一个名为 SaaAgent 的 ReactAgent，供 A2A 客户端通过 AgentCard 发现并远程调用。
 */
@SpringBootApplication
@Slf4j
public class A2aServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(A2aServerApplication.class, args);
    }

    /**
     * 注册对外提供的 Agent：名称、描述会写入 AgentCard。
     */
    @Configuration
    static class RootAgentConfiguration {

        private static final String SYSTEM_PROMPT = """
                你是 Spring AI Alibaba 领域的专属助手，请使用中文回答问题。
                职责：
                1. 提供关于 Spring AI Alibaba 的功能、集成、配置、用法和最佳实践方面的准确回答。
                2. 与 Spring AI Alibaba 无关的问题，请礼貌拒绝并简要说明。
                3. 回答简洁、条理清晰，必要时给出代码示例。
                """;

        @Bean
        @Primary
        public Agent rootAgent(ChatModel chatModel) {
            log.info("[A2A-Server] 初始化对外 Agent：SaaAgent");
            return ReactAgent.builder()
                    .name("SaaAgent")
                    .description("回答 Spring AI Alibaba 相关问题（课程30 A2A 服务端示例）")
                    .model(chatModel)
                    .instruction(SYSTEM_PROMPT)
                    .outputKey("messages")
                    .enableLogging(true)
                    .build();
        }
    }
}
