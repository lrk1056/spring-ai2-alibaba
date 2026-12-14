package com.lrk.controller;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 课程8工程1：本地工具 / 外部 SSE MCP / 外部 StreamHTTP MCP 调用演示接口。
 * 外部服务不可达时返回明确提示而不是抛 500。
 */
@Slf4j
@RestController
@RequestMapping("/mcp")
public class McpInvokeController {

    @Resource(name = "localChatClient")
    private ChatClient localChatClient;

    @Resource(name = "mcpChatClient")
    private ChatClient mcpChatClient;

    @Resource(name = "sseChatClient")
    private ChatClient sseChatClient;

    @Resource(name = "streamableChatClient")
    private ChatClient streamableChatClient;

    /** Spring AI 根据 yaml 配置自动创建的同步 MCP 客户端（惰性初始化） */
    @Resource
    private List<McpSyncClient> mcpSyncClients;

    /** 本地 @Tool 工具调用，无需任何外部 MCP 服务 */
    @GetMapping("/local")
    public String local(String question) {
        try {
            return localChatClient.prompt().user(question).call().content();
        } catch (Exception e) {
            log.warn("本地工具调用失败", e);
            return "【本地工具调用失败】请确认 AI_DASHSCOPE_API_KEY 已设置。原因：" + rootMessage(e);
        }
    }

    /** 外部 SSE MCP 服务（http://localhost:9000/sse）的工具调用；不可达时返回明确错误 */
    @GetMapping("/sse")
    public String sse(String question) {
        return callWithMcp(sseChatClient, question, "SSE", "http://localhost:9000/sse");
    }

    /** 外部 StreamHTTP MCP 服务（http://localhost:9001/mcp）的工具调用；不可达时返回明确错误 */
    @GetMapping("/streamable")
    public String streamable(String question) {
        return callWithMcp(streamableChatClient, question, "StreamHTTP", "http://localhost:9001/mcp");
    }

    /**
     * 列出当前已连接的 MCP 工具名（按连接分组）。
     * listTools() 会触发惰性握手，服务不可达时会等待 request-timeout，因此加 5 秒保护，
     * 超时后返回说明信息，避免接口把请求线程卡住。
     */
    @GetMapping("/tools")
    public Map<String, Object> tools() {
        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mcp-tools-probe");
            thread.setDaemon(true);
            return thread;
        });
        CompletableFuture<Map<String, Object>> future = CompletableFuture.supplyAsync(() -> {
            Map<String, Object> result = new LinkedHashMap<>();
            List<Map<String, Object>> connections = new ArrayList<>();
            for (McpSyncClient client : mcpSyncClients) {
                Map<String, Object> item = new LinkedHashMap<>();
                McpSchema.Implementation info = client.getClientInfo();
                item.put("client", info != null ? info.name() : "unknown");
                item.put("initialized", client.isInitialized());
                try {
                    List<String> names = client.listTools().tools().stream()
                            .map(McpSchema.Tool::name)
                            .toList();
                    item.put("tools", names);
                } catch (Exception e) {
                    item.put("error", "工具列表获取失败：" + rootMessage(e));
                }
                connections.add(item);
            }
            result.put("connectionCount", mcpSyncClients.size());
            result.put("connections", connections);
            return result;
        }, executor);

        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("connectionCount", mcpSyncClients.size());
            result.put("note", "连接外部 MCP 服务超时，请确认 9000/9001 端口上的服务已启动");
            result.put("connections", List.of());
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("connectionCount", mcpSyncClients.size());
            result.put("note", "获取 MCP 工具列表失败：" + rootMessage(e));
            return result;
        } finally {
            executor.shutdownNow();
        }
    }

    /** 用指定 ChatClient 调模型；外部 MCP 异常统一转成可读文本，不抛出 500 */
    private String callWithMcp(ChatClient client, String question, String transport, String endpoint) {
        try {
            String answer = client.prompt().user(question).call().content();
            return "[" + transport + "] " + answer;
        } catch (Exception e) {
            log.warn("{} MCP 调用失败（{}）", transport, endpoint, e);
            return "【" + transport + " MCP 服务不可用】" + endpoint
                    + " 未启动或无法连接，请先启动对应的外部 MCP 服务。原因：" + rootMessage(e);
        }
    }

    /** 取最内层的异常说明，避免嵌套异常信息过长 */
    private String rootMessage(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return message != null && !message.isBlank() ? message : root.getClass().getSimpleName();
    }
}
