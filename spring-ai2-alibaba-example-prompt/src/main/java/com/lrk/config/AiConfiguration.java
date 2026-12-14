package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ChatClient 统一在此声明，业务类只按名称注入，避免散落 new 构建逻辑。
 * 本工程同时提供一个"带占位符默认系统提示词"和一个"无任何系统提示词"的实例，便于对照。
 */
@Configuration
public class AiConfiguration {

    /**
     * 带占位符的默认系统提示词：{voice} 在请求时通过 system params 填充。
     * 注意 Spring AI 2.1 的实际行为：请求级 .system(...) 会覆盖这里的默认系统提示词，
     * 因此 /prompt/system 用请求级写法演示，本 Bean 用于展示 defaultSystem 的配置方式。
     */
    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .defaultSystem("你是一个以{voice}风格回答的助手")
                .build();
    }

    /** 纯用户提示词对照用：不设置任何系统提示词 */
    @Bean
    public ChatClient plainChatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }
}
