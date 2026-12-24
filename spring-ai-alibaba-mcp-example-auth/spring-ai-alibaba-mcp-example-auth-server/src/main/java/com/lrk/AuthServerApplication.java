package com.lrk;

import com.lrk.service.SecureCityWeatherService;
import com.lrk.service.TimeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.Arrays;

/**
 * 统一 MCP 鉴权服务端：
 * 1. 自定义 Header（token-1）鉴权
 * 2. X-API-Key 鉴权
 * 3. OAuth2 Client Credentials 鉴权，授权服务内嵌在本应用
 */
@Slf4j
@SpringBootApplication
public class AuthServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServerApplication.class, args);
    }

    /**
     * 把 @Tool 方法注册为 MCP 工具，供 /mcp 端点暴露。
     * 包含 TimeService（时间工具）与 SecureCityWeatherService（安全天气工具）。
     */
    @Bean
    public ToolCallbackProvider mcpTools(TimeService timeService, SecureCityWeatherService weatherService) {
        ToolCallbackProvider provider = MethodToolCallbackProvider.builder()
                .toolObjects(timeService, weatherService)
                .build();
        log.info("MCP 工具注册完成，工具列表：{}", Arrays.stream(provider.getToolCallbacks())
                .map(callback -> callback.getToolDefinition().name())
                .toList());
        return provider;
    }
}
