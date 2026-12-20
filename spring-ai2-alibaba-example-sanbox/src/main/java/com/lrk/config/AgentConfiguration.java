package com.lrk.config;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.sandbox.ToolkitInit;
import com.lrk.tools.CalculatorTool;
import com.lrk.tools.WeatherTool;
import io.agentscope.runtime.sandbox.box.BaseSandbox;
import io.agentscope.runtime.sandbox.box.BrowserSandbox;
import io.agentscope.runtime.sandbox.manager.SandboxService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent 配置：同一套工具，两种调用引擎，供前端切换对比。
 *
 * <ul>
 *   <li>ReactAgent（工厂方法，每请求构建）：agent-framework 的图编排引擎，
 *       推理→选工具→执行→观察走图节点，过程可观测、可扩展（hook / interceptor），是本课主角；</li>
 *   <li>ChatClient（单例）：Spring AI 的模型直连客户端，工具循环在其内部自动完成，
 *       写法最简，作为对照组帮助理解两者的定位差异。</li>
 * </ul>
 * 两个引擎共用同一份本地工具、同一个系统提示词和同一套沙箱会话（按 sessionId 复用容器），
 * 回答质量对比才公平。
 */
@Configuration
public class AgentConfiguration {

    /**
     * 两个引擎共用的系统提示词
     */
    private static final String INSTRUCTION = """
            你是一个乐于助人的助手，可以使用提供的工具回答问题：
            - 数学运算请优先使用计算器工具（add/subtract/multiply/divide）
            - 城市天气查询使用 getWeather 工具
            - 需要真实运行代码（Python/Shell）时使用沙箱工具 runPythonCode / runShellCommand
            - 需要访问网页获取信息时使用 browserNavigate 工具
            请用中文回答，并给出工具执行的结果。
            """;

    private final ChatModel chatModel;
    private final SandboxService sandboxService;
    private final SandboxSessionRegistry sandboxSessions;
    private final CalculatorTool calculatorTool;
    private final WeatherTool weatherTool;

    public AgentConfiguration(ChatModel chatModel, SandboxService sandboxService, SandboxSessionRegistry sandboxSessions, CalculatorTool calculatorTool, WeatherTool weatherTool) {
        this.chatModel = chatModel;
        this.sandboxService = sandboxService;
        this.sandboxSessions = sandboxSessions;
        this.calculatorTool = calculatorTool;
        this.weatherTool = weatherTool;
    }

    /**
     * 引擎一工厂：按 sessionId 构建 ReactAgent（每次请求调用一次）。
     * ReactAgent 本身仍是"一次性"的，但工具背后的沙箱容器由 SandboxSessionRegistry
     * 按 sessionId 复用，不会每请求新建容器。
     */
    public ReactAgent createReactAgent(String sessionId) {
        return ReactAgent.builder()
                .name("sandbox-assistant")
                .description("带沙箱执行能力的助手：可计算、查天气、执行 Python/Shell、操作浏览器")
                .model(chatModel)
                .instruction(INSTRUCTION)
                .tools(toolsFor(sessionId))
                .build();
    }

    /**
     * 引擎二：ChatClient 单例。系统提示词全局固定；工具不在这里固化，
     * 而是每次请求通过 prompt().tools(...) 传入，保证沙箱会话与请求 sessionId 对齐。
     */
    @Bean
    public ChatClient sandboxChatClient() {
        return ChatClient.builder(chatModel)
                .defaultSystem(INSTRUCTION)
                .build();
    }

    /**
     * 会话工具集（两个引擎共用）：
     * <ul>
     *   <li>计算器四则运算 + 天气查询（本地函数工具，无状态）；</li>
     *   <li>BaseSandbox：runPythonCode / runShellCommand（容器按会话复用）；</li>
     *   <li>BrowserSandbox：browserNavigate（容器按会话复用）。</li>
     * </ul>
     */
    public List<ToolCallback> toolsFor(String sessionId) {
        List<ToolCallback> tools = new ArrayList<>();

        // 1. 本地自定义工具
        tools.add(calculatorTool.addTool());
        tools.add(calculatorTool.subtractTool());
        tools.add(calculatorTool.multiplyTool());
        tools.add(calculatorTool.divideTool());
        tools.add(weatherTool.getWeatherTool());

        // 2. 沙箱工具：同一 sessionId 拿到同一实例 → 复用同一容器
        BaseSandbox baseSandbox = sandboxSessions.base(sessionId);
        tools.add(ToolkitInit.RunPythonCodeTool(baseSandbox));
        tools.add(ToolkitInit.RunShellCommandTool(baseSandbox));

        // 3. 浏览器工具
        BrowserSandbox browserSandbox = sandboxSessions.browser(sessionId);
        tools.add(ToolkitInit.BrowserNavigateTool(browserSandbox));

        return tools;
    }
}
