package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.lrk.tools.LocalFallbackTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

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

    /** 业务侧总开关：设为 false 时，即使 classpath 有 MCP starter 也不装 MCP 工具 */
    @Value("${mcp.enabled:true}")
    private boolean mcpEnabled;

    /**
     * 把 {@link LocalFallbackTools} 的 {@code @Tool} 方法转成 Spring AI 的 ToolCallbackProvider。
     * 注意不能在方法签名里直接注入 {@code ToolCallbackProvider}，因为 MCP 自动配置也提供了一个同类型 Bean，会按类型冲突。
     */
    private MethodToolCallbackProvider localToolProvider(LocalFallbackTools localFallbackTools) {
        return MethodToolCallbackProvider.builder().toolObjects(localFallbackTools).build();
    }

    /**
     * MCP + 本地降级工具版 ChatClient。
     *
     * <p>工具回调提供器在每次请求时才展开（DefaultChatClientUtils 会调用 provider.getToolCallbacks()），
     * 所以 Server 从"在线"变为"离线"时，下一次请求会重新感知，Controller 可捕获异常并切换到 localChatClient。
     */
    @Bean
    public ChatClient mcpChatClient(DashScopeChatModel chatModel,
                                    ObjectProvider<SyncMcpToolCallbackProvider> mcpToolProvider,
                                    LocalFallbackTools localFallbackTools) {
        List<ToolCallbackProvider> providers = new ArrayList<>();
        if (mcpEnabled) {
            SyncMcpToolCallbackProvider mcp = mcpToolProvider.getIfAvailable();
            if (mcp != null) {
                providers.add(mcp);
            }
            else {
                log.warn("未找到 SyncMcpToolCallbackProvider Bean，mcpChatClient 仅注册本地降级工具");
            }
        }
        else {
            log.info("mcp.enabled=false，mcpChatClient 不注册 MCP 工具");
        }
        providers.add(localToolProvider(localFallbackTools));

        return ChatClient.builder(chatModel)
                .defaultSystem("你是天气查询助手。优先使用 MCP 工具 getWeatherForecast；"
                        + "仅当 MCP 工具不可用或回答失败时，才使用本地工具 getWeatherLocal。"
                        + "回答保持简短中文。")
                .defaultToolCallbacks(providers.toArray(new ToolCallbackProvider[0]))
                .build();
    }

    /**
     * 纯本地工具版 ChatClient：Server 未启动时的稳定路径，不依赖任何 MCP Bean。
     */
    @Bean
    public ChatClient localChatClient(DashScopeChatModel chatModel,
                                      LocalFallbackTools localFallbackTools) {
        return ChatClient.builder(chatModel)
                .defaultSystem("你是天气查询助手。请调用本地工具 getWeatherLocal 查询，并用简短中文回答。")
                .defaultToolCallbacks(localToolProvider(localFallbackTools))
                .build();
    }
}
