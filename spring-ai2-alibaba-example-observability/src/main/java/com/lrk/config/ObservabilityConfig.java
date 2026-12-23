package com.lrk.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 可观测性装配：
 * CustomerObservationHandler 声明为 @Component 后，Spring Boot 的 Observation 自动配置会把容器中的 ObservationHandler Bean 统一注册到全局 ObservationRegistry，无需手工注册。
 * ChatClient 复用自动配置的 Builder（已绑定 ObservationRegistry 与可观测性配置）。
 */
@Configuration
public class ObservabilityConfig {

    /**
     * 构建应用使用的 ChatClient。
     * <p>
     * Builder 由 Spring AI 自动配置提供，已绑定 DashScopeChatModel、ObservationRegistry 与观测相关配置，
     * 因此这里直接 build 即可，不需要手工创建模型实例；所有对话接口共享同一个 ChatClient。
     */
    @Bean
    public ChatClient chatClient(ChatClient.Builder builder) {
        return builder.build();
    }
}
