package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.lrk.tools.LocalTools;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * ChatClient 统一在此声明；业务类按 Bean 名称注入，避免在 Controller 里散落构建逻辑。
 * <ul>
 *     <li>localChatClient：只挂本地 @Tool，验证最小工具调用闭环。</li>
 *     <li>mcpChatClient：本地工具 + 全部 MCP 连接的工具。</li>
 *     <li>sseChatClient / streamableChatClient：按连接名过滤，只挂对应传输的 MCP 工具。</li>
 * </ul>
 * 注意：不要在 Bean 初始化时调用 getToolCallbacks() 固化工具，注册 provider 即可，
 * 让工具列表在每次请求时展开，服务端上下线才能被感知。
 */
@Slf4j
@Configuration
public class AiConfiguration {

    /** 只使用本地工具：无需任何外部 MCP 服务 */
    @Bean
    public ChatClient localChatClient(DashScopeChatModel chatModel, LocalTools localTools) {
        return ChatClient.builder(chatModel)
                .defaultToolCallbacks(ToolCallbacks.from(localTools))
                .build();
    }

    /** 本地工具 + 所有 MCP 连接（SSE 与 Streamable HTTP）的工具 */
    @Bean
    public ChatClient mcpChatClient(DashScopeChatModel chatModel,
                                    LocalTools localTools,
                                    List<McpSyncClient> mcpSyncClients) {
        return ChatClient.builder(chatModel)
                .defaultToolCallbacks(ToolCallbacks.from(localTools))
                .defaultToolCallbacks(new SyncMcpToolCallbackProvider(mcpSyncClients))
                .build();
    }

    /** 本地工具 + 仅 external-sse 连接的工具 */
    @Bean
    public ChatClient sseChatClient(DashScopeChatModel chatModel,
                                    LocalTools localTools,
                                    List<McpSyncClient> mcpSyncClients) {
        return ChatClient.builder(chatModel)
                .defaultToolCallbacks(ToolCallbacks.from(localTools))
                .defaultToolCallbacks(new SyncMcpToolCallbackProvider(clientsOf(mcpSyncClients, "external-sse")))
                .build();
    }

    /** 本地工具 + 仅 external-http 连接的工具 */
    @Bean
    public ChatClient streamableChatClient(DashScopeChatModel chatModel,
                                           LocalTools localTools,
                                           List<McpSyncClient> mcpSyncClients) {
        return ChatClient.builder(chatModel)
                .defaultToolCallbacks(ToolCallbacks.from(localTools))
                .defaultToolCallbacks(new SyncMcpToolCallbackProvider(clientsOf(mcpSyncClients, "external-http")))
                .build();
    }

    /**
     * 按连接名挑选客户端。clientInfo().name() 由 Spring AI 拼成“客户端名 - 连接名”，
     * 所以用 endsWith 匹配 yaml 中 connections 下的 key。
     * <p>
     * 这里在“客户端列表”层面过滤，而不是只用 McpToolFilter 过滤工具：
     * SyncMcpToolCallbackProvider 会对传入的每个客户端先执行 listTools()，
     * 若把不可达的其它连接也传进去，即使工具被过滤掉仍会触发握手而报错。
     */
    private List<McpSyncClient> clientsOf(List<McpSyncClient> all, String connectionName) {
        List<McpSyncClient> matched = all.stream()
                .filter(client -> {
                    McpSchema.Implementation info = client.getClientInfo();
                    return info != null && info.name() != null && info.name().endsWith(connectionName);
                })
                .toList();
        if (matched.isEmpty()) {
            log.warn("未找到名为 {} 的 MCP 连接，该 ChatClient 只保留本地工具", connectionName);
        }
        return matched;
    }
}
