package com.lrk.service;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.lrk.config.AgentConfiguration;
import com.lrk.config.SandboxSessionRegistry;
import com.lrk.model.ChatRequest;
import com.lrk.model.ChatResponse;
import com.lrk.model.ToolInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Agent 服务：承接 Controller 的聊天请求，按 mode 路由到两种调用引擎。
 *
 * <ul>
 *   <li>react-agent（默认）：ReactAgent 图编排，推理→工具→观察的多轮循环显式建模；</li>
 *   <li>chat-client：ChatClient 直连模型，工具循环在客户端内部自动完成，一行代码。</li>
 * </ul>
 * 两者挂同一份工具与提示词；沙箱容器按 sessionId 复用（SandboxSessionRegistry），
 * 同一会话连续提问时，第二次起容器已就绪，明显更快。
 */
@Slf4j
@Service
public class AgentService {

    public static final String MODE_REACT_AGENT = "react-agent";
    public static final String MODE_CHAT_CLIENT = "chat-client";

    /** 未传 sessionId 时的兜底值：让 curl / api.http 演示也能享受容器复用 */
    private static final String DEFAULT_SESSION_ID = "default-session";

    private final AgentConfiguration agentConfiguration;
    private final ChatClient sandboxChatClient;
    private final SandboxSessionRegistry sandboxSessions;

    public AgentService(AgentConfiguration agentConfiguration, ChatClient sandboxChatClient, SandboxSessionRegistry sandboxSessions) {
        this.agentConfiguration = agentConfiguration;
        this.sandboxChatClient = sandboxChatClient;
        this.sandboxSessions = sandboxSessions;
    }

    /**
     * 处理一次聊天请求：按 mode 路由引擎，返回最终回答与耗时。
     */
    public ChatResponse chat(ChatRequest request) {
        long startTime = System.currentTimeMillis();
        String mode = normalizeMode(request.getMode());
        String sessionId = normalizeSessionId(request.getSessionId());
        try {
            String answer;
            if (MODE_CHAT_CLIENT.equals(mode)) {
                answer = chatByChatClient(request.getMessage(), sessionId);
            } else {
                answer = chatByReactAgent(request.getMessage(), sessionId);
            }
            long processingTime = System.currentTimeMillis() - startTime;

            return ChatResponse.builder()
                    .message(answer)
                    .success(true)
                    .engine(mode)
                    .timestamp(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                    .processingTimeMs(processingTime)
                    .build();
        } catch (Exception e) {
            log.error("Agent 调用失败，mode={}，sessionId={}", mode, sessionId, e);
            throw new RuntimeException("聊天请求处理失败", e);
        }
    }

    /** 重置会话：清空状态并释放该会话的沙箱容器 */
    public void reset(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            sandboxSessions.release(sessionId.trim());
            log.info("已释放会话 {} 的沙箱容器", sessionId);
        }
    }

    /** 引擎一：ReactAgent 图编排（按 sessionId 取/建沙箱会话）。call() 的受检异常由上层统一捕获 */
    private String chatByReactAgent(String message, String sessionId) throws GraphRunnerException {
        ReactAgent agent = agentConfiguration.createReactAgent(sessionId);
        AssistantMessage reply = agent.call(new UserMessage(message));
        return reply.getText();
    }

    /** 引擎二：ChatClient 直连；工具按请求传入，沙箱会话与 sessionId 对齐 */
    private String chatByChatClient(String message, String sessionId) {
        List<ToolCallback> tools = agentConfiguration.toolsFor(sessionId);
        return sandboxChatClient.prompt()
                .user(message)
                .tools(tools.toArray(new ToolCallback[0]))
                .call()
                .content();
    }

    /** 未知 mode 一律回落到 react-agent，前端传空也走默认引擎 */
    private String normalizeMode(String mode) {
        return MODE_CHAT_CLIENT.equals(mode) ? MODE_CHAT_CLIENT : MODE_REACT_AGENT;
    }

    private String normalizeSessionId(String sessionId) {
        return (sessionId == null || sessionId.isBlank()) ? DEFAULT_SESSION_ID : sessionId.trim();
    }

    /**
     * 工具清单：供前端展示两种引擎共用的全部工具。
     */
    public List<ToolInfo> listTools() {
        List<ToolInfo> tools = new ArrayList<>();
        tools.add(ToolInfo.builder().name("add").description("加法").category("calculator").build());
        tools.add(ToolInfo.builder().name("subtract").description("减法").category("calculator").build());
        tools.add(ToolInfo.builder().name("multiply").description("乘法").category("calculator").build());
        tools.add(ToolInfo.builder().name("divide").description("除法").category("calculator").build());
        tools.add(ToolInfo.builder().name("getWeather").description("城市天气查询（模拟）").category("weather").build());
        tools.add(ToolInfo.builder().name("runPythonCode").description("在 Docker 沙箱中执行 Python 代码").category("sandbox").build());
        tools.add(ToolInfo.builder().name("runShellCommand").description("在 Docker 沙箱中执行 Shell 命令").category("sandbox").build());
        tools.add(ToolInfo.builder().name("browserNavigate").description("在 Docker 沙箱浏览器中打开网页并返回快照").category("sandbox").build());
        return tools;
    }
}
