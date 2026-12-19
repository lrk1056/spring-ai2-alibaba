package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.lrk.tools.DateTimeTools;
import com.lrk.tools.OrderTools;
import com.lrk.tools.WeatherTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 配置：把散落在各处的 @Tool 方法汇总成 ToolCallbackProvider，再挂到统一的 ChatClient 上。
 */
@Configuration
public class AiConfiguration {

    /**
     * MethodToolCallbackProvider 会扫描传入对象上的 @Tool 方法，生成 ToolCallback[]。
     * 单独声明成 Bean 的好处是可复用、可测试，Controller 不需要知道工具对象的装配细节。
     */
    @Bean
    public ToolCallbackProvider toolCallbackProvider(WeatherTools weatherTools, DateTimeTools dateTimeTools, OrderTools orderTools) {
        return MethodToolCallbackProvider.builder().toolObjects(weatherTools, dateTimeTools, orderTools).build();
    }

    /**
     * Spring AI 2.1 中 ChatClient 侧方法名为 defaultTools / tools
     */
    @Bean
    public ChatClient chatClient(DashScopeChatModel chatModel, ToolCallbackProvider toolCallbackProvider) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new SimpleLoggerAdvisor())
                // 使用 Spring 管理的工具 Bean，确保 @Resource / 构造器依赖已完成注入
                .defaultTools(toolCallbackProvider)
                .build();
    }
}
