package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 课程4：基于内存的会话记忆配置。
 * <p>
 * ChatClient 本身是无状态的，会话数据全部由 SessionService 管理。
 * 本工程显式声明三个 Bean，便于后续把内存仓库替换成 Redis / JDBC 仓库。
 */
@Configuration
public class AiConfiguration {

    /**
     * 内存会话仓库：会话与事件只放在 JVM 堆内存（ConcurrentHashMap）中，进程重启即清空。
     */
    @Bean
    public InMemorySessionRepository inMemorySessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    /**
     * 会话服务：统一负责建会话、追加消息、读取活动视图、按元数据查询与删除。
     * <p>
     * defaultTimeToLive(30 天)：新会话默认 30 天后过期；
     * allowSystemMessages(false)：系统提示词属于“配置”而不是“对话”，默认不写进会话日志。
     */
    @Bean
    public SessionService sessionService(InMemorySessionRepository sessionRepository) {
        return DefaultSessionService.builder()
                .sessionRepository(sessionRepository)
                .defaultTimeToLive(Duration.ofDays(30))
                .allowSystemMessages(false)
                .build();
    }

    /**
     * 带会话记忆的 ChatClient。
     * <p>
     * SessionAdvisors.builder(sessionService).build() 一次装配两个 Advisor：
     * - SessionTurnAdvisor：一轮调用开始时确保会话存在、结束时做轮次收尾；
     * - SessionMemoryAdvisor：模型调用前自动把历史消息装入提示词，调用后自动把本轮消息写回会话。
     * <p>
     * 也就是说，Advisor 自动完成“读会话历史 → 调模型 → 写会话历史”，
     * Controller 只需在每次请求时带上 sessionId，不需要手工维护消息列表。
     */
    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel, SessionService sessionService) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }
}
