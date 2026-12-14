package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.fastjson2.JSON;
import com.lrk.tools.LocalTools;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

/**
 * ChatClient 统一在此声明；业务类按 Bean 名称注入，避免在 Controller 里散落构建逻辑。
 * <ul>
 *     <li>localChatClient：只挂本地 @Tool，验证最小工具调用闭环。</li>
 *     <li>mcpChatClient：本地工具 + 全部 MCP 连接的工具。</li>
 *     <li>stdioChatClient / sseChatClient / streamableChatClient：按连接名过滤，只挂对应传输的 MCP 工具。</li>
 * </ul>
 * 注意：不要在 Bean 初始化时调用 getToolCallbacks() 固化工具，注册 provider 即可，
 * 让工具列表在每次请求时展开，服务端上下线才能被感知。
 */
@Slf4j
@Configuration
public class AiConfiguration {

    @Resource
    private LocalTools localTools;
    @Resource
    private SessionService sessionService;
    @Resource
    private List<McpSyncClient> mcpSyncClients;
    @Resource
    private DashScopeChatModel chatModel;

    private SimpleLoggerAdvisor simpleLoggerAdvisor = new SimpleLoggerAdvisor(req -> {
        try {
            // 使用 Spring Boot 自动注入的 ObjectMapper 进行序列化
            return new ObjectMapper().writeValueAsString(req);
        } catch (Exception e) {
            return "Request JSON Serialization Error: " + e.getMessage();
        }
    }, resp -> resp.getResult().getOutput().getText(), Integer.MAX_VALUE);

    /**
     * 只使用本地工具：无需任何外部 MCP 服务
     */
    @Bean
    public ChatClient localChatClient() {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))
                .defaultAdvisors(simpleLoggerAdvisor)
                .defaultTools(localTools)
                .build();
    }

    /**
     * 本地工具 + 所有 MCP 连接（SSE 与 Streamable HTTP）的工具
     */
    @Bean
    public ChatClient mcpChatClient() {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))
                .defaultAdvisors(simpleLoggerAdvisor)
                .defaultTools(localTools)
                .defaultTools(new SyncMcpToolCallbackProvider(mcpSyncClients))
                .build();
    }

    /**
     * 本地工具 + 仅 external-sse 连接的工具
     */
    @Bean
    public ChatClient sseChatClient() {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))
                .defaultAdvisors(simpleLoggerAdvisor)
                .defaultTools(localTools)
                .defaultTools(new SyncMcpToolCallbackProvider(clientsOf(mcpSyncClients, "external-sse")))
                .build();
    }

    /**
     * 本地工具 + 仅 external-http 连接的工具
     */
    @Bean
    public ChatClient streamableChatClient() {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))
                .defaultAdvisors(simpleLoggerAdvisor)
                .defaultTools(localTools)
                .defaultTools(new SyncMcpToolCallbackProvider(clientsOf(mcpSyncClients, "external-http")))
                .build();
    }

    /**
     * 本地工具 + 仅 external-stdio 连接的工具（应用拉起 uv run weather.py 子进程）
     */
    @Bean
    public ChatClient stdioChatClient() {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(SessionAdvisors.builder(sessionService).build().toArray(Advisor[]::new))
                .defaultAdvisors(simpleLoggerAdvisor)
                .defaultTools(new SyncMcpToolCallbackProvider(clientsOf(mcpSyncClients, "external-stdio")))
                .build();
    }

    /**
     * 按连接名挑选客户端。clientInfo().name() 由 Spring AI 拼成“客户端名 - 连接名”，
     * 所以用 endsWith 匹配 yaml 中 connections 下的 key。
     * <p>
     * 这里在“客户端列表”层面过滤，而不是只用 McpToolFilter 过滤工具： SyncMcpToolCallbackProvider 会对传入的每个客户端先执行 listTools()，若把不可达的其它连接也传进去，即使工具被过滤掉仍会触发握手而报错。
     */
    private List<McpSyncClient> clientsOf(List<McpSyncClient> all, String connectionName) {
        List<McpSyncClient> matched = all.stream()
                .filter(client -> Optional.ofNullable(client.getClientInfo())
                        .map(McpSchema.Implementation::name)
                        .filter(name -> name.endsWith(connectionName))
                        .isPresent())
                .toList();
        if (matched.isEmpty()) {
            log.warn("未找到名为 {} 的 MCP 连接，该 ChatClient 只保留本地工具", connectionName);
        }
        return matched;
    }
}
