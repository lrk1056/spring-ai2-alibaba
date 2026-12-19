package com.lrk.config;

import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.systemone.SystemOneDecisionModel;
import org.springframework.ai.systemone.api.SystemOneClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 把 SystemOne 客户端适配成 Spring AI 的 {@link DecisionModel}。
 *
 * <p>DecisionModel 与 ChatModel 是两套接口：前者一次调用可以同时回答多个
 * 选择题、是非题和评分题，适合分流、审核、打分等“短决策”场景。</p>
 */
@Configuration
@EnableConfigurationProperties(DecisionProperties.class)
public class DecisionConfig {

    @Bean
    public DecisionModel decisionModel(DecisionProperties properties) {
        SystemOneClient client = SystemOneClient.builder()
                // 用 Supplier 而不是固定字符串：未配置 Key 时仍能启动，便于前端展示配置提示。
                .apiKey(properties::getApiKey)
                .baseUrl(properties.getBaseUrl())
                .defaultModel(properties.getModel())
                .timeout(properties.getTimeout())
                .build();
        return SystemOneDecisionModel.builder(client).build();
    }
}
