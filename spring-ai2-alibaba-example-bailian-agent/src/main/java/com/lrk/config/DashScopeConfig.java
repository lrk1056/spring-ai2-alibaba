package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程14 的 DashScope 基础客户端配置。
 *
 * <p>DashScopeAgent 与 DashScopeChatModel 都实现了 ChatModel，因此自动 ChatClient 配置会因
 * 多个候选而歧义。各功能改为从 dashScopeChatModel 单独创建 ChatClient，避免 Advisor 相互污染。</p>
 */
@Configuration
public class DashScopeConfig {

    /**
     * 云端知识库读取、写入与检索使用的 DashScope API 客户端。
     */
    @Bean
    public DashScopeApi dashScopeApi(@Value("${spring.ai.dashscope.api-key}") String apiKey) {
        return DashScopeApi.builder().apiKey(apiKey).build();
    }
}
