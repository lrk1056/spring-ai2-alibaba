package com.lrk.controller;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 课程8工程3：MCP Client 的三个观测接口。
 *
 * <p>三级降级流程：
 * <ol>
 *   <li>惰性连接：{@code initialized: false}，Server 不在线也能启动；</li>
 *   <li>可选注入：{@link ObjectProvider} + {@code mcp.enabled}，缺 MCP Bean 不炸启动；</li>
 *   <li>本地替代：探测失败 / 调用异常时用 {@code localChatClient} 调 {@code getWeatherLocal}。</li>
 * </ol>
 */
@Slf4j
@RestController
@RequestMapping("/client")
public class McpClientController {

    /**
     * 与 MODERN 连接 unreachable-cool-down 默认值对齐：不可达后 30 秒内不再反复探测
     */
    private static final long MCP_COOL_DOWN_MS = 30_000L;

    @Resource
    private ChatClient mcpChatClient;

    @Resource
    private ChatClient localChatClient;

    /**
     * 可选注入：MCP 被禁用时容器中根本没有这两个 Bean
     */
    private final ObjectProvider<SyncMcpToolCallbackProvider> mcpToolProvider;

    private final ObjectProvider<List<McpSyncClient>> mcpClientsProvider;

    @Value("${mcp.enabled:true}")
    private boolean mcpEnabled;

    private volatile long lastUnreachableAt = 0L;

    private volatile int lastMcpToolCount = 0;

    private volatile String lastError = "";

    public McpClientController(ObjectProvider<SyncMcpToolCallbackProvider> mcpToolProvider,
                               ObjectProvider<List<McpSyncClient>> mcpClientsProvider) {
        this.mcpToolProvider = mcpToolProvider;
        this.mcpClientsProvider = mcpClientsProvider;
    }

    /**
     * 自动选择：先探测 MCP，可用则走 MCP（其 ChatClient 同时挂了本地工具作兜底），
     * 探测失败或模型调用异常则立即切到纯本地 ChatClient。
     */
    @GetMapping("/chat")
    public String chat(@RequestParam(name = "question", defaultValue = "北京天气怎么样？") String question) {
        if (probeMcp()) {
            try {
                log.info("使用 MCP 工具处理问题：{}", question);
                return mcpChatClient.prompt().user(question).call().content();
            } catch (Exception e) {
                log.warn("MCP 调用失败，转入本地降级：{}", e.getMessage());
                markUnreachable(e);
            }
        }
        return callLocal(question);
    }

    /**
     * /client/chat 的流式版本：MCP 失败时自动切到本地流式调用
     */
    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@RequestParam(name = "question", defaultValue = "北京天气怎么样？") String question) {
        if (probeMcp()) {
            log.info("使用 MCP 工具处理流式问题：{}", question);
            return mcpChatClient.prompt().user(question).stream().content()
                    .onErrorResume(e -> {
                        log.warn("MCP 流式调用失败，转入本地降级：{}", e.getMessage());
                        markUnreachable(e);
                        return callLocalStream(question);
                    });
        }
        return callLocalStream(question);
    }

    /**
     * 强制走 MCP，不做本地降级，便于观察 Server 未启动时的不可达行为。
     * 这里刻意仍返回 HTTP 200 + 说明文字，方便在 api.http 中对比结果。
     */
    @GetMapping("/chat/mcp-only")
    public String chatMcpOnly(@RequestParam(name = "question", defaultValue = "北京天气怎么样？") String question) {
        if (!mcpEnabled) {
            return "MCP 已被 mcp.enabled=false 关闭，无法走 MCP；请使用 /client/chat（本地降级）。";
        }
        SyncMcpToolCallbackProvider provider = mcpToolProvider.getIfAvailable();
        if (provider == null) {
            return "未找到 SyncMcpToolCallbackProvider Bean，请检查 spring.ai.mcp.client.enabled / toolcallback.enabled。";
        }
        try {
            ToolCallback[] callbacks = provider.getToolCallbacks();
            if (callbacks.length == 0) {
                return "MCP 连接存在但没有可用工具，请检查 Server（localhost:8088）是否启动。";
            }
            log.info("强制使用 MCP 工具处理问题：{}", question);
            return mcpChatClient.prompt()
                    .system("必须调用 MCP 工具 getWeatherForecast 查询天气，禁止使用本地工具 getWeatherLocal。用简短中文回答。")
                    .user(question)
                    .call()
                    .content();
        } catch (Exception e) {
            markUnreachable(e);
            return "MCP 不可达，本次不降级：" + e.getClass().getSimpleName() + " - " + e.getMessage() + "。请先启动 MCP Server（localhost:8088）。";
        }
    }

    /**
     * /client/chat/mcp-only 的流式版本：不降级，失败时以文本分片说明原因
     */
    @GetMapping(value = "/chat/mcp-only/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatMcpOnlyStream(@RequestParam(name = "question", defaultValue = "北京天气怎么样？") String question) {
        if (!mcpEnabled) {
            return Flux.just("MCP 已被 mcp.enabled=false 关闭，无法走 MCP；请使用 /client/chat（本地降级）。");
        }
        SyncMcpToolCallbackProvider provider = mcpToolProvider.getIfAvailable();
        if (provider == null) {
            return Flux.just("未找到 SyncMcpToolCallbackProvider Bean，请检查 spring.ai.mcp.client.enabled / toolcallback.enabled。");
        }
        try {
            if (provider.getToolCallbacks().length == 0) {
                return Flux.just("MCP 连接存在但没有可用工具，请检查 Server（localhost:8088）是否启动。");
            }
            log.info("强制使用 MCP 工具处理流式问题：{}", question);
            return mcpChatClient.prompt()
                    .system("必须调用 MCP 工具 getWeatherForecast 查询天气，禁止使用本地工具 getWeatherLocal。用简短中文回答。")
                    .user(question)
                    .stream()
                    .content()
                    .onErrorResume(e -> {
                        markUnreachable(e);
                        return Flux.just("MCP 不可达，本次不降级：" + e.getClass().getSimpleName() + " - " + e.getMessage() + "。请先启动 MCP Server（localhost:8088）。");
                    });
        } catch (Exception e) {
            markUnreachable(e);
            return Flux.just("MCP 不可达，本次不降级：" + e.getClass().getSimpleName() + " - " + e.getMessage() + "。请先启动 MCP Server（localhost:8088）。");
        }
    }

    /**
     * 观测接口：返回 MCP 开关、客户端数量、惰性初始化状态、探测到的工具数与当前生效策略。
     * 注意：probeMcp() 会触发惰性连接，Server 未启动时首次调用最多等待 request-timeout（30s）。
     */
    @GetMapping("/status")
    public Map<String, Object> status() {
        List<McpSyncClient> clients = mcpClientsProvider.getIfAvailable(List::of);
        long initializedCount = clients.stream().filter(McpSyncClient::isInitialized).count();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mcpEnabled", mcpEnabled);
        result.put("mcpClientCount", clients.size());
        result.put("initializedClientCount", initializedCount);
        result.put("mcpAvailable", probeMcp());
        result.put("mcpToolCount", lastMcpToolCount);
        result.put("activeStrategy", isMcpAvailableNow() ? "MCP 工具（mcpChatClient，带本地兜底）" : "本地工具（localChatClient）");
        result.put("coolDownRemainingMs", Math.max(0, MCP_COOL_DOWN_MS - (System.currentTimeMillis() - lastUnreachableAt)));
        result.put("lastError", lastError);
        return result;
    }

    // ------------------------------------------------------------------
    // 直接操作 MCP Server 的能力：工具 / 资源 / 提示词
    // 与 ChatClient 的自动调用不同，这里由前端显式发起，便于观察协议细节。
    // ------------------------------------------------------------------

    /**
     * 工具清单：名称、描述与入参 schema
     */
    @GetMapping("/tools")
    public List<Map<String, Object>> listTools() {
        return requireClient().listTools().tools().stream().map(tool -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", tool.name());
            item.put("description", tool.description());
            item.put("inputSchema", tool.inputSchema());
            return item;
        }).toList();
    }

    /**
     * 调用指定工具，body 为该工具的参数 JSON
     */
    @PostMapping("/tools/{name}")
    public Map<String, Object> callTool(@PathVariable String name,
                                        @RequestBody(required = false) Map<String, Object> arguments) {
        McpSchema.CallToolResult result = requireClient().callTool(McpSchema.CallToolRequest.builder(name)
                .arguments(arguments == null ? Map.of() : arguments)
                .build());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tool", name);
        out.put("isError", result.isError());
        out.put("content", result.content());
        return out;
    }

    /**
     * 资源清单
     */
    @GetMapping("/resources")
    public List<Map<String, Object>> listResources() {
        return requireClient().listResources().resources().stream().map(resource -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("uri", resource.uri());
            item.put("name", resource.name());
            item.put("description", resource.description());
            item.put("mimeType", resource.mimeType());
            return item;
        }).toList();
    }

    /**
     * 读取指定资源
     */
    @GetMapping("/resources/read")
    public Map<String, Object> readResource(@RequestParam String uri) {
        McpSchema.ReadResourceResult result = requireClient()
                .readResource(McpSchema.ReadResourceRequest.builder(uri).build());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("uri", uri);
        out.put("contents", result.contents());
        return out;
    }

    /**
     * 提示词清单
     */
    @GetMapping("/prompts")
    public List<Map<String, Object>> listPrompts() {
        return requireClient().listPrompts().prompts().stream().map(prompt -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", prompt.name());
            item.put("description", prompt.description());
            item.put("arguments", prompt.arguments());
            return item;
        }).toList();
    }

    /**
     * 渲染指定提示词，body 为提示词参数 JSON
     */
    @PostMapping("/prompts/{name}")
    public Map<String, Object> getPrompt(@PathVariable String name,
                                         @RequestBody(required = false) Map<String, Object> arguments) {
        McpSchema.GetPromptResult result = requireClient().getPrompt(McpSchema.GetPromptRequest.builder(name)
                .arguments(arguments == null ? Map.of() : arguments)
                .build());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", name);
        out.put("description", result.description());
        out.put("messages", result.messages());
        return out;
    }

    /**
     * 取一个可用的 MCP 客户端；首次调用会触发 initialize 握手
     */
    private McpSyncClient requireClient() {
        List<McpSyncClient> clients = mcpClientsProvider.getIfAvailable(List::of);
        if (clients.isEmpty()) {
            throw new IllegalStateException("没有可用的 MCP 客户端，请确认 mcp.enabled=true 且 Server 已启动");
        }
        McpSyncClient client = clients.get(0);
        if (!client.isInitialized()) {
            client.initialize();
        }
        return client;
    }

    /**
     * 调用本地降级 ChatClient
     */
    private String callLocal(String question) {
        log.info("MCP 不可用，使用本地工具处理问题：{}", question);
        return localChatClient.prompt().user(question).call().content();
    }

    /**
     * 本地降级的流式版本
     */
    private Flux<String> callLocalStream(String question) {
        log.info("MCP 不可用，使用本地工具处理流式问题：{}", question);
        return localChatClient.prompt().user(question).stream().content();
    }

    /**
     * 探测 MCP 是否可用。冷却期内直接判定不可用，避免每次请求都等待 30 秒超时。
     * 底层 provider.getToolCallbacks() 会调用 client.listTools()，惰性连接也由此真正建立。
     */
    private boolean probeMcp() {
        if (!mcpEnabled || isInCoolDown()) {
            return false;
        }
        try {
            SyncMcpToolCallbackProvider provider = mcpToolProvider.getIfAvailable();
            if (provider == null) {
                markUnreachable(new IllegalStateException("SyncMcpToolCallbackProvider Bean 不存在"));
                return false;
            }
            ToolCallback[] callbacks = provider.getToolCallbacks();
            if (callbacks.length == 0) {
                markUnreachable(new IllegalStateException("MCP Server 未暴露任何工具"));
                return false;
            }
            lastMcpToolCount = callbacks.length;
            lastError = "";
            return true;
        } catch (Exception e) {
            log.warn("探测 MCP 失败，进入冷却期：{}", e.getMessage());
            markUnreachable(e);
            return false;
        }
    }

    private boolean isInCoolDown() {
        return lastUnreachableAt > 0 && System.currentTimeMillis() - lastUnreachableAt < MCP_COOL_DOWN_MS;
    }

    private boolean isMcpAvailableNow() {
        return mcpEnabled && !isInCoolDown() && lastMcpToolCount > 0;
    }

    /**
     * 记录失败时间与原因，供 /status 观测；冷却结束后自动重新探测
     */
    private void markUnreachable(Throwable e) {
        lastUnreachableAt = System.currentTimeMillis();
        lastMcpToolCount = 0;
        String message = StrUtil.blankToDefault(e.getMessage(), e.getClass().getSimpleName());
        lastError = StrUtil.subPre(message, 300);
    }
}
