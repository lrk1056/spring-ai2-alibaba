package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程19：NL2SQL 的 ChatClient。
 * 不设置默认系统提示词——本示例的提示词全部由 classpath:/sql-prompt-template.st 模板文件控制，
 * 请求时注入 {question}（自然语言问题）与 {ddl}（建表语句）两个参数。
 */
@Configuration
public class AiConfiguration {

    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }
}
