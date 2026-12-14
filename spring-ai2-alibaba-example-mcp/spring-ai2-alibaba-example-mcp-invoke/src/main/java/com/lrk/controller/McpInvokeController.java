package com.lrk.controller;

import cn.hutool.core.util.StrUtil;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpSseClientProperties;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpStdioClientProperties;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpStreamableHttpClientProperties;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 课程8工程1：本地工具 / stdio / SSE / StreamHTTP 四种 MCP 调用演示接口。
 */
@Slf4j
@RestController
@RequestMapping("/mcp")
public class McpInvokeController {

    @Resource
    private ChatClient localChatClient;
    @Resource
    private ChatClient mcpChatClient;
    @Resource
    private ChatClient sseChatClient;
    @Resource
    private ChatClient streamableChatClient;
    @Resource
    private ChatClient stdioChatClient;

    /**
     * Spring AI 根据 yaml 配置自动创建的同步 MCP 客户端（惰性初始化）
     */
    @Resource
    private List<McpSyncClient> mcpSyncClients;

    /**
     * 会话记忆服务：底层是 MySQL 的 JdbcSessionRepository
     */
    @Resource
    private SessionService sessionService;

    /**
     * 下面三个属性对象直接绑定 application.yaml，用于展示实际连接地址，避免再硬编码一份
     */
    @Resource
    private McpStdioClientProperties stdioClientProperties;
    @Resource
    private McpSseClientProperties sseClientProperties;
    @Resource
    private McpStreamableHttpClientProperties streamableHttpClientProperties;



    /**
     * /mcp/stdio 的流式版本
     */
    @GetMapping(value = "/stdio/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stdioStream(
            @RequestParam(value = "question") String question,
            @RequestParam(value = "sessionId") String sessionId,
            @RequestParam(value = "userId") String userId) {
        var p = stdioClientProperties.getConnections().get("external-stdio");
        String endpoint = p == null ? "external-stdio" : (p.command() + " " + String.join(" ", p.args())).trim();
        log.info("stdio MCP 调用：{}", endpoint);
        return Flux.defer(() -> Flux.concat(
                        Flux.just("[stdio] "),
                        stdioChatClient.prompt().user(question)
                                .advisors(s -> {
                                    SessionAdvisors.session(sessionId).accept(s);
                                    s.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY, Map.of(SessionAttributes.PRINCIPAL_NAME, userId));
                                })
                                .stream().content()))
                .onErrorResume(e -> {
                    log.warn("stdio MCP 流式调用失败（{}）", endpoint, e);
                    return Flux.just("【stdio MCP 服务不可用】" + endpoint + " 未启动或无法连接，请先启动对应的外部 MCP 服务。原因：" + rootMessage(e));
                });
    }


    /**
     * /mcp/local 的流式版本
     */
    @GetMapping(value = "/local/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> localStream(
            @RequestParam(value = "question") String question,
            @RequestParam(value = "sessionId") String sessionId,
            @RequestParam(value = "userId") String userId) {
        return Flux.defer(() -> localChatClient.prompt().user(question)
                        .advisors(s -> {
                            SessionAdvisors.session(sessionId).accept(s);
                            s.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY, Map.of(SessionAttributes.PRINCIPAL_NAME, userId));
                        })
                        .stream().content())
                .onErrorResume(e -> {
                    log.warn("本地工具流式调用失败", e);
                    return Flux.just("【本地工具调用失败】原因：" + rootMessage(e));
                });
    }

    /**
     * /mcp/sse 的流式版本
     */
    @GetMapping(value = "/sse/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> sseStream(
            @RequestParam(value = "question") String question,
            @RequestParam(value = "sessionId") String sessionId,
            @RequestParam(value = "userId") String userId) {
        var p = sseClientProperties.getConnections().get("external-sse");
        String endpoint = p == null ? "external-sse"
                : StrUtil.isBlank(p.sseEndpoint()) ? p.url()
                : StrUtil.removeSuffix(p.url(), "/") + "/" + StrUtil.removePrefix(p.sseEndpoint(), "/");
        return Flux.defer(() -> Flux.concat(
                        Flux.just("[SSE] "),
                        sseChatClient.prompt().user(question)
                                .advisors(s -> {
                                    SessionAdvisors.session(sessionId).accept(s);
                                    s.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY, Map.of(SessionAttributes.PRINCIPAL_NAME, userId));
                                })
                                .stream().content()))
                .onErrorResume(e -> {
                    log.warn("SSE MCP 流式调用失败（{}）", endpoint, e);
                    return Flux.just("【SSE MCP 服务不可用】" + endpoint + " 未启动或无法连接，请先启动对应的外部 MCP 服务。原因：" + rootMessage(e));
                });
    }


    /**
     * /mcp/streamable 的流式版本
     */
    @GetMapping(value = "/streamable/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamableStream(
            @RequestParam(value = "question") String question,
            @RequestParam(value = "sessionId") String sessionId,
            @RequestParam(value = "userId") String userId) {
        var p = streamableHttpClientProperties.getConnections().get("external-http");
        String endpoint = p == null ? "external-http"
                : StrUtil.isBlank(p.endpoint()) ? p.url()
                : StrUtil.removeSuffix(p.url(), "/") + "/" + StrUtil.removePrefix(p.endpoint(), "/");
        return Flux.defer(() -> Flux.concat(
                        Flux.just("[StreamHTTP] "),
                        streamableChatClient.prompt().user(question)
                                .advisors(s -> {
                                    SessionAdvisors.session(sessionId).accept(s);
                                    s.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY, Map.of(SessionAttributes.PRINCIPAL_NAME, userId));
                                })
                                .stream().content()))
                .onErrorResume(e -> {
                    log.warn("StreamHTTP MCP 流式调用失败（{}）", endpoint, e);
                    return Flux.just("【StreamHTTP MCP 服务不可用】" + endpoint + " 未启动或无法连接，请先启动对应的外部 MCP 服务。原因：" + rootMessage(e));
                });
    }

    /**
     * 会话列表：按归属人（principalName 索引）查询 MySQL 中的会话。
     */
    @GetMapping("/memory/sessions")
    public List<Map<String, Object>> sessions(
            @RequestParam(value = "userId") String userId) {
        return sessionService.findByMetadata(SessionAttributes.PRINCIPAL_NAME, userId).stream()
                .map(session -> Map.of(
                        "id", session.id(),
                        "createdAt", session.createdAt().toString(),
                        "metadata", session.metadata()))
                .toList();
    }

    /**
     * 查看某个会话的活动视图：模型实际看到的历史消息（来自 MySQL）。
     */
    @GetMapping("/memory/history")
    public List<Map<String, String>> history(String sessionId) {
        return sessionService.getActiveMessages(sessionId).stream()
                .map(m -> Map.of(
                        "role", m.getMessageType().name(),
                        "content", StrUtil.nullToEmpty(m.getText())))
                .toList();
    }

    /**
     * 清空会话：SessionService.delete 会级联删除 AI_SESSION_EVENT / AI_SESSION_INDEX 中的关联记录。
     */
    @DeleteMapping("/memory/clear")
    public String clear(String sessionId) {
        String id = sessionId;
        sessionService.delete(id);
        log.info("会话 {} 已从 MySQL 删除", id);
        return "会话 " + id + " 已删除";
    }

    /**
     * 列出当前已连接的 MCP 工具名（按连接分组）。
     * listTools() 会触发惰性握手，服务不可达时会等待 request-timeout，因此加 30 秒保护，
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
                item.put("client", Optional.ofNullable(info)
                        .map(McpSchema.Implementation::name)
                        .filter(StrUtil::isNotBlank)
                        .orElse("unknown"));
                try {
                    List<String> names = client.listTools().tools().stream()
                            .map(McpSchema.Tool::name)
                            .toList();
                    item.put("tools", names);
                } catch (Exception e) {
                    item.put("error", "工具列表获取失败：" + rootMessage(e));
                }
                // listTools() 会触发惰性握手，放在它之后读才能反映真实状态
                item.put("initialized", client.isInitialized());
                connections.add(item);
            }
            result.put("connectionCount", mcpSyncClients.size());
            result.put("connections", connections);
            return result;
        }, executor);

        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("connectionCount", mcpSyncClients.size());
            result.put("note", "连接外部 MCP 服务超时，请确认网络可访问 ModelScope 且本地 uv 可用");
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

    /**
     * 取最内层的异常说明，避免嵌套异常信息过长
     */
    private String rootMessage(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = StrUtil.blankToDefault(root.getMessage(), root.getClass().getSimpleName());
        return message;
    }
}
