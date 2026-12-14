package com.lrk.config;

import com.lrk.tools.LocalFallbackTools;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 统一声明两个 ChatClient，业务侧按名称注入：
 *
 * <ul>
 *   <li>{@code mcpChatClient}：MCP 工具 + 本地降级工具；MCP Provider 通过 {@link ObjectProvider} 可选注入，
 *       MCP 依赖缺失或开关关闭时不会导致启动失败（第二层降级）。</li>
 *   <li>{@code localChatClient}：只注册本地工具，用于 Server 明确不可达时的稳定路径。</li>
 * </ul>
 */
@Slf4j
@Configuration
public class AiConfiguration {

    /**
     * 业务侧总开关：设为 false 时，即使 classpath 有 MCP starter 也不装 MCP 工具
     */
    @Value("${mcp.enabled:true}")
    private boolean mcpEnabled;

    @Resource
    private LocalFallbackTools localFallbackTools;

    /**
     * MCP + 本地降级工具版 ChatClient。
     *
     * <p>注入 Spring AI 自动配置的 prototype {@link ChatClient.Builder}，保留观测与 spring.ai.tools.* 配置。
     * MCP Provider 在每次请求时才展开工具，Server 从"在线"变为"离线"时下一次请求会重新感知；
     * 本地工具是 {@code @Tool} 对象，由 defaultTools 内部转成 ToolCallback，构建时展开一次即可。
     */
    @Bean
    public ChatClient mcpChatClient(ChatClient.Builder builder, ObjectProvider<SyncMcpToolCallbackProvider> mcpToolProvider) {
        List<Object> tools = new ArrayList<>();
        if (mcpEnabled) {
            // 添加 MCP-server 工具
            Optional.ofNullable(mcpToolProvider.getIfAvailable()).ifPresentOrElse(tools::add, () -> log.warn("未找到 SyncMcpToolCallbackProvider Bean，mcpChatClient 仅注册本地降级工具"));
        } else {
            log.info("mcp.enabled=false，mcpChatClient 不注册 MCP 工具");
        }
        tools.add(localFallbackTools);

        return builder
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .defaultSystem("你是天气查询助手。优先使用 MCP 工具 getWeatherForecast；"
                        + "仅当 MCP 工具不可用或回答失败时，才使用本地工具 getWeatherLocal。"
                        + "回答保持简短中文。")
                .defaultTools(tools.toArray())
                .build();
    }

    /**
     * 纯本地工具版 ChatClient：Server 未启动时的稳定路径，不依赖任何 MCP Bean。
     */
    @Bean
    public ChatClient localChatClient(ChatClient.Builder builder) {
        return builder
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .defaultSystem("你是天气查询助手。请调用本地工具 getWeatherLocal 查询，并用简短中文回答。")
                .defaultTools(localFallbackTools)
                .build();
    }
}
