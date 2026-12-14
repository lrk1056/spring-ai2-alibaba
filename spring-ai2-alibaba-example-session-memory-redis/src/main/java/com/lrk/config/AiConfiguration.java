package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.lrk.repository.RedisSessionRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Session Memory + Redis 的 Bean 装配。
 *
 * <p>ChatClient 自身无状态；会话元数据与事件日志都在 SessionService 后面的
 * SessionRepository 里。这里把 Redis 实现挂到 SessionService，再把 SessionAdvisors
 * 挂到 ChatClient：业务代码只管传 sessionId，历史读写由 advisor 自动完成。
 */
@Configuration
public class AiConfiguration {

    /**
     * SessionRepository 的 Redis 实现。StringRedisTemplate 由 Boot 的 Redis 自动配置提供，
     * 连接参数来自 application.yaml 的 spring.data.redis.url。
     */
    @Bean
    public SessionRepository sessionRepository() {
        // Repository 内部通过 @Resource 注入 Boot 自动配置的 StringRedisTemplate
        return new RedisSessionRepository();
    }

    /**
     * SessionService 是业务侧统一入口。默认 TTL 30 天；系统提示词按框架默认不入库。
     */
    @Bean
    public SessionService sessionService(SessionRepository sessionRepository, @Value("${app.session.ttl-days:30}") long ttlDays) {
        return DefaultSessionService.builder()
                .sessionRepository(sessionRepository)
                .defaultTimeToLive(Duration.ofDays(ttlDays))
                .allowSystemMessages(false)
                .build();
    }

    /**
     * 带会话记忆的 ChatClient
     */
    @Bean
    public ChatClient sessionChatClient(DashScopeChatModel chatModel, SessionService sessionService) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService)
                        .compaction(new TurnCountTrigger(20), WindowCompactionStrategy.builder().lastTurns(10).build())     // 压缩策略
                        .asyncCompaction(true)  // 异步压缩
                        .build().toArray(Advisor[]::new))
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }
}
