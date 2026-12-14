package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.lrk.advisor.MyTimingAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** ChatClient 统一在此声明；业务类只按名称注入，避免散落 new 构建逻辑 */
@Configuration
public class AiConfiguration {

    /** 内置日志 Advisor：Spring AI 提供的 SimpleLoggerAdvisor，可在 DEBUG 级别看到完整请求/响应 */
    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }

    /** 自定义 Advisor 版：演示 CallAdvisor / StreamAdvisor 的执行时机与 getOrder 顺序 */
    @Bean
    public ChatClient customAdvisorChatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new MyTimingAdvisor(), new SimpleLoggerAdvisor())
                .build();
    }
}
