package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ChatClient 统一在此声明；业务类只按名称注入，避免散落 new 构建逻辑。
 * <p>
 * ChatClient 本身无状态，会话状态全部放在 SessionService（这里是 JdbcSessionRepository，落到 MySQL）。
 * 挂上 SessionAdvisors 的 ChatClient 就像"执行器"：每次调用自动读取会话视图、调模型、把新消息追加回日志，
 * 自己什么都不保存。调用时必须传 sessionId（{@code SessionAdvisors.session(id)}）。
 */
@Configuration
public class AiConfiguration {

    /**
     * 带 MySQL 会话记忆的 ChatClient。
     * <p>
     * sessionService 由 spring-ai-starter-model-session-jdbc 自动配置提供，这里直接注入。
     * SessionAdvisors.builder(...).build() 一次性装好两个 advisor：
     * SessionTurnAdvisor（建会话/收尾/压缩）+ SessionMemoryAdvisor（装历史/存消息）。
     */
    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel, SessionService sessionService) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))   // 内部一次性实例化装好 SessionTurnAdvisor 和 SessionMemoryAdvisor 两个组件
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }
}
