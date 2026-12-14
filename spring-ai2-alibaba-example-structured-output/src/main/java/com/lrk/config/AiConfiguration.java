package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ChatClient 统一在此声明；业务类按名称注入，避免散落 new 构建逻辑。
 * 结构化输出只依赖 call()，但仍统一挂 SimpleLoggerAdvisor，便于观察请求与原始响应。
 */
@Configuration
public class AiConfiguration {

    /** 自动配置已提供 DashScopeChatModel Bean，这里直接注入并构建 ChatClient */
    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }
}
