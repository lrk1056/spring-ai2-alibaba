package com.lrk.service;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONObject;
import com.lrk.tools.LocalClientTools;
import lombok.extern.slf4j.Slf4j;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.McpHttpClientTransportAuthorizationException;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 三种鉴权模式共用一套业务：
 * - header：token-1 自定义 Header
 * - apikey：X-API-Key
 * - oauth2：先向授权服务器取 client_credentials 令牌，再带 Bearer Token
 */
@Slf4j
@Service
public class AuthMcpChatService {

    private static final String MODE_HEADER = "header";
    private static final String MODE_API_KEY = "apikey";
    private static final String MODE_OAUTH2 = "oauth2";

    private final ChatClient.Builder chatClientBuilder;
    private final LocalClientTools localClientTools;

    // 按鉴权模式缓存 MCP 客户端，避免每次请求都重新 initialize
    private final Map<String, McpSyncClient> clients = new ConcurrentHashMap<>();

    // OAuth2 令牌缓存：tokenExpireAt 为令牌过期时间，提前 30 秒刷新
    private volatile String cachedToken;
    private volatile Instant tokenExpireAt = Instant.EPOCH;

    // MCP Server 的 Streamable HTTP 地址与 OAuth2 授权服务器地址
    @Value("${auth.mcp.server-url:http://localhost:8105}")
    private String serverUrl;

    @Value("${auth.mcp.authority:http://localhost:8105}")
    private String authority;

    // OAuth2 客户端凭证（与授权服务器中注册的 mcp-client 对应）
    @Value("${auth.mcp.client-id:mcp-client}")
    private String clientId;
    @Value("${auth.mcp.client-secret:secret}")
    private String clientSecret;

    // 自定义 Header 模式使用的请求头名称与值
    @Value("${auth.mcp.header-name:token-1}")
    private String headerName;

    @Value("${auth.mcp.header-value:yingzi-1}")
    private String headerValue;

    // API Key 模式使用的请求头名称与值
    @Value("${auth.mcp.api-key-name:X-API-Key}")
    private String apiKeyName;

    @Value("${auth.mcp.api-key-value:mycustomapikey}")
    private String apiKeyValue;

    // 无权限演示使用的错误凭据：仍携带请求头，但值与授权凭据不一致
    @Value("${auth.mcp.invalid-header-value:invalid-token}")
    private String invalidHeaderValue;

    @Value("${auth.mcp.invalid-api-key-value:invalid-apikey}")
    private String invalidApiKeyValue;

    @Value("${auth.mcp.invalid-bearer-token:invalid-token}")
    private String invalidBearerToken;

    public AuthMcpChatService(ChatClient.Builder chatClientBuilder, LocalClientTools localClientTools) {
        this.chatClientBuilder = chatClientBuilder;
        this.localClientTools = localClientTools;
    }

    /**
     * 按指定鉴权模式连接 MCP Server，把工具回调交给 ChatClient，由大模型决定是否调用工具。
     */
    public String chat(String mode, String question) {
        return chat(mode, question, true);
    }

    public String chat(String mode, String question, boolean authorized) {
        long start = System.currentTimeMillis();
        String normalizedMode = normalizeMode(mode);
        McpSyncClient client = getClient(normalizedMode, authorized);
        // 从 MCP 客户端拉取工具列表并转换成 Spring AI 的 ToolCallback
        ToolCallback[] mcpCallbacks = new SyncMcpToolCallbackProvider(client).getToolCallbacks();
        // 客户端本地工具：不经过 MCP Server，用于和服务端工具区分
        ToolCallback[] localCallbacks = ToolCallbacks.from(localClientTools);
        ToolCallback[] allCallbacks = Stream.concat(Arrays.stream(mcpCallbacks), Arrays.stream(localCallbacks)).toArray(ToolCallback[]::new);
        List<String> mcpToolNames = Arrays.stream(mcpCallbacks).map(callback -> callback.getToolDefinition().name()).toList();
        List<String> localToolNames = Arrays.stream(localCallbacks).map(callback -> callback.getToolDefinition().name()).toList();
        log.info("开始 AI 对话调用，鉴权模式：{}，权限状态：{}，问题：{}，服务端 MCP 工具：{}，客户端本地工具：{}", normalizedMode, authState(authorized), question, mcpToolNames, localToolNames);
        try {
            // 这里会发起网络请求调用 DashScope 大模型，模型可能会触发 MCP 工具或客户端本地工具调用
            String answer = chatClientBuilder.build()
                    .prompt(question)
                    .system("你是 MCP 鉴权示例助手。查询时间、天气等服务端能力时调用 MCP 工具；用户明确要求查询客户端本地信息时调用客户端本地工具 getLocalClientInfo。回答简短中文。")
                    .advisors(new SimpleLoggerAdvisor())
                    .tools(allCallbacks)
                    .call()
                    .content();
            log.info("AI 对话调用完成，鉴权模式：{}，权限状态：{}，耗时：{} ms，回答：{}", normalizedMode, authState(authorized), System.currentTimeMillis() - start, StrUtil.subPre(answer, 500));
            return answer;
        }
        catch (Exception ex) {
            log.error("AI 对话调用失败，鉴权模式：{}，权限状态：{}，耗时：{} ms，原因：{}", normalizedMode, authState(authorized), System.currentTimeMillis() - start, ex.getMessage(), ex);
            throw ex;
        }
    }

    /**
     * 直接列出当前鉴权模式下 MCP Server 暴露的工具，不经过大模型。
     */
    public List<String> listTools(String mode) {
        return listTools(mode, true);
    }

    public List<String> listTools(String mode, boolean authorized) {
        long start = System.currentTimeMillis();
        String normalizedMode = normalizeMode(mode);
        McpSyncClient client = getClient(normalizedMode, authorized);
        List<String> tools = client.listTools().tools().stream()
                .map(tool -> tool.name() + " - " + tool.description())
                .toList();
        log.info("MCP 工具列表拉取完成，鉴权模式：{}，权限状态：{}，耗时：{} ms，工具数量：{}，工具列表：{}", normalizedMode, authState(authorized), System.currentTimeMillis() - start, tools.size(), tools);
        return tools;
    }

    private McpSyncClient getClient(String mode, boolean authorized) {
        // 客户端缓存区分“有权限 / 无权限”，避免错误凭据与正确凭据共用连接
        String key = normalizeMode(mode) + ":" + (authorized ? "authorized" : "unauthorized");
        McpSyncClient cached = clients.get(key);
        if (cached != null) {
            log.info("命中缓存的 MCP 客户端，鉴权模式：{}，权限状态：{}", mode, authState(authorized));
            return cached;
        }
        // computeIfAbsent 保证同一模式和权限状态只创建一次客户端
        return clients.computeIfAbsent(key, k -> createClient(mode, authorized));
    }

    private String authState(boolean authorized) {
        return authorized ? "有权限" : "无权限";
    }

    /**
     * 根据模式创建 MCP 客户端，并初始化握手。
     */
    private McpSyncClient createClient(String mode, boolean authorized) {
        log.info("开始创建 MCP 客户端，鉴权模式：{}，权限状态：{}，服务地址：{}/mcp", mode, authState(authorized), serverUrl);
        // 根据模式和权限状态选择请求头值：无权限时仍携带请求头，但使用错误值
        McpSyncHttpClientRequestCustomizer customizer = switch (mode) {
            // 自定义 Header：直接写入 token-1
            case MODE_HEADER -> (builder, method, uri, body, context) -> {
                log.info("MCP 网络请求（自定义 Header 鉴权），权限状态：{}，方法：{}，地址：{}", authState(authorized), method, uri);
                builder.header(headerName, authorized ? headerValue : invalidHeaderValue);
            };
            // API Key：写入 X-API-Key
            case MODE_API_KEY -> (builder, method, uri, body, context) -> {
                log.info("MCP 网络请求（API Key 鉴权），权限状态：{}，方法：{}，地址：{}", authState(authorized), method, uri);
                builder.header(apiKeyName, authorized ? apiKeyValue : invalidApiKeyValue);
            };
            // OAuth2：有权限时取令牌（带缓存）；无权限时携带错误 Bearer Token 模拟未授权
            case MODE_OAUTH2 -> (builder, method, uri, body, context) -> {
                log.info("MCP 网络请求（OAuth2 鉴权），权限状态：{}，方法：{}，地址：{}", authState(authorized), method, uri);
                String token = authorized ? getAccessToken() : invalidBearerToken;
                builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            };
            default -> throw new IllegalArgumentException("不支持的鉴权模式: " + mode);
        };

        // Streamable HTTP 传输层：连接到 Server 的 /mcp 端点，并挂上上面的请求头定制器
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(serverUrl)
                .endpoint("/mcp")
                .httpRequestCustomizer(customizer)
                .build();

        // 同步 MCP 客户端：初始化握手会实际走一次鉴权，鉴权失败会在这里抛异常
        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(30))
                .build();

        // 初始化握手，失败时抛异常
        log.info("开始 MCP 初始化握手，鉴权模式：{}，权限状态：{}，服务地址：{}/mcp", mode, authState(authorized), serverUrl);
        try {
            client.initialize();
        }
        catch (RuntimeException ex) {
            // 401/403 被 MCP SDK 包装成鉴权异常，转换成明确的无权限错误返回给前端
            if (isAuthorizationException(ex)) {
                log.warn("MCP 初始化握手失败，鉴权模式：{}，权限状态：{}，原因：请求凭据无权限", mode, authState(authorized));
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "MCP 鉴权失败：当前请求凭据无权限（401）");
            }
            throw ex;
        }
        log.info("MCP 客户端初始化完成，鉴权模式：{}，权限状态：{}，服务地址：{}", mode, authState(authorized), serverUrl);
        return client;
    }

    /** 判断异常链中是否包含 MCP 传输层的鉴权失败异常 */
    private boolean isAuthorizationException(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof McpHttpClientTransportAuthorizationException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String normalizeMode(String mode) {
        // 未传 mode 时默认使用自定义 Header 模式；统一转小写并校验合法性
        String value = mode == null ? MODE_HEADER : mode.trim().toLowerCase();
        if (!List.of(MODE_HEADER, MODE_API_KEY, MODE_OAUTH2).contains(value)) {
            throw new IllegalArgumentException("不支持的鉴权模式: " + mode);
        }
        return value;
    }

    /**
     * 以 client_credentials 方式向授权服务器申请访问令牌，带简单缓存。
     */
    private String getAccessToken() {
        // 快路径：令牌存在且离过期还有 30 秒以上，直接复用
        if (cachedToken != null && Instant.now().isBefore(tokenExpireAt.minusSeconds(30))) {
            log.info("OAuth2 令牌缓存命中，有效期至：{}", tokenExpireAt);
            return cachedToken;
        }

        // 双检锁：并发首次取令牌时只请求一次授权服务器
        synchronized (this) {
            if (cachedToken != null && Instant.now().isBefore(tokenExpireAt.minusSeconds(30))) {
                log.info("OAuth2 令牌缓存命中，有效期至：{}", tokenExpireAt);
                return cachedToken;
            }

            // OAuth2 客户端凭证方式：Basic 认证头为 Base64(clientId:clientSecret)
            String basic = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("scope", "mcp.read");

            String tokenUrl = authority + "/oauth2/token";
            try {
                log.info("开始向授权服务器申请 OAuth2 令牌，地址：{}，clientId：{}", tokenUrl, clientId);
                // 向授权服务器的令牌端点申请访问令牌
                String body = RestClient.create()
                        .post()
                        .uri(tokenUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .body(String.class);

                // 解析响应：access_token 和 expires_in（默认 3600 秒）
                JSONObject root = JSONObject.parseObject(body);
                cachedToken = root.getString("access_token");
                long expiresIn = root.getLongValue("expires_in", 3600L);
                tokenExpireAt = Instant.now().plusSeconds(expiresIn);
                log.info("OAuth2 令牌获取成功，有效期：{} 秒，过期时间：{}", expiresIn, tokenExpireAt);
                return cachedToken;
            }
            catch (RuntimeException ex) {
                log.error("OAuth2 令牌申请失败，地址：{}，原因：{}", tokenUrl, ex.getMessage(), ex);
                throw ex;
            }
        }
    }
}
