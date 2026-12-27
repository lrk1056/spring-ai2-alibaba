package com.lrk.agent.a2aclient.config;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.Agent;
import com.alibaba.cloud.ai.graph.agent.a2a.A2aRemoteAgent;
import com.alibaba.cloud.ai.graph.agent.a2a.AgentCardProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程30：A2A 客户端配置。
 * <p>
 * 使用静态 AgentCard（application.yaml 中 spring.ai.alibaba.a2a.client.card.* 自动装配为 AgentCardProvider）
 * 构建远程 Agent 代理 A2aRemoteAgent；调用时会把消息发往服务端的 /a2a JSON-RPC 接口。
 */
@Configuration
@Slf4j
public class A2aClientConfig {

    @Bean
    public Agent rootAgent(AgentCardProvider agentCardProvider) {
        log.info("[A2A-Client] 初始化远程 Agent：SaaAgent（指向 http://127.0.0.1:8110/a2a）");
        return A2aRemoteAgent.builder()
                .agentCardProvider(agentCardProvider)
                .name("SaaAgent")
                .description("通过 A2A 协议远程调用课程30 的 SaaAgent")
                .instruction("请使用中文回答关于 Spring AI Alibaba 的问题。")
                .outputKey("messages")
                .shareState(true)
                .build();
    }
}
