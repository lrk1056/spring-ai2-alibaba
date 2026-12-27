package com.lrk.agent.a2aclient.controller;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.agent.Agent;
import com.lrk.agent.a2aclient.support.ChatRequest;
import com.lrk.agent.a2aclient.support.ChatResponse;
import com.lrk.agent.a2aclient.support.AgentSupport;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * 课程30：A2A 客户端对话接口（转发给远程 SaaAgent）。
 */
@RestController
@RequestMapping("/a2a-client")
@Slf4j
public class A2aClientController {

    private final Agent rootAgent;

    public A2aClientController(Agent rootAgent) {
        this.rootAgent = rootAgent;
    }

    /**
     * 同步调用远程 Agent。
     */
    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        if (request.message() == null || request.message().isBlank()) {
            return new ChatResponse(null, null, false, "问题不能为空");
        }
        log.info("[A2A-Client] 向远程 SaaAgent 发送问题：{}", request.message());
        try {
            Optional<OverAllState> stateOpt = rootAgent.invoke(request.message());
            if (stateOpt.isEmpty()) {
                return new ChatResponse(null, null, false, "远程 Agent 没有返回结果");
            }
            Object value = stateOpt.get().value("messages").orElse(null);
            String answer =  extractFromObject(value);
            if (AgentSupport.isApiKeyError(answer)) {
                return new ChatResponse(null, null, false, "远程 SaaAgent 调用模型失败：请检查服务端（8110）或客户端的 AI_DASHSCOPE_API_KEY 是否已正确配置");
            }
            log.info("[A2A-Client] 收到远程 Agent 回答，长度：{}", answer == null ? 0 : answer.length());
            return new ChatResponse(answer, null, true, null);
        } catch (Exception e) {
            log.error("[A2A-Client] 远程调用失败：{}", e.getMessage(), e);
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            if (msg.contains("Connection refused") || msg.contains("ConnectException")) {
                msg = "无法连接 A2A 服务端（http://127.0.0.1:8110），请先启动 spring-ai-alibaba-example-agent-a2a-server";
            }
            return new ChatResponse(null, null, false, "远程调用失败：" + msg);
        }
    }

    /**
     * 流式调用远程 Agent（SSE）：服务端不支持流式时，也会在结束后返回整段文本。
     */
    @PostMapping(value = "/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> stream(@RequestBody ChatRequest request) throws GraphRunnerException {
        log.info("[A2A-Client] 发起流式远程调用，问题：{}", request.message());
        return rootAgent.stream(request.message())
                .filter(nodeOutput -> !nodeOutput.isSTART() && !nodeOutput.isEND())
                .map(nodeOutput -> {
                    if (nodeOutput instanceof StreamingOutput streamingOutput) {
                        return streamingOutput.chunk();
                    }
                    Map<String, Object> data = nodeOutput.state().data();
                    return data.containsKey("messages") ? extractFromObject(data.get("messages")) : "";
                })
                .filter(text -> text != null && !text.isBlank())
                .onErrorResume(e -> {
                    log.error("[A2A-Client] 流式远程调用失败：{}", e.getMessage(), e);
                    return Flux.just("远程调用失败：" + e.getMessage());
                });
    }

    private String extractFromObject(Object value) {
        if (value == null) {
            return "没有返回内容";
        }
        if (value instanceof Message message) {
            return message.getText();
        }
        if (value instanceof List<?> list && !list.isEmpty()) {
            // messages 列表里混有系统提示、用户消息、工具消息等，这里从后往前找最后一条助手消息
            for (int i = list.size() - 1; i >= 0; i--) {
                Object item = list.get(i);
                if (item instanceof AssistantMessage message) {
                    return message.getText();
                }
                if (item instanceof Message message && message.getMessageType() == MessageType.ASSISTANT) {
                    return message.getText();
                }
            }
            Object last = list.get(list.size() - 1);
            if (last instanceof Message message) {
                return message.getText();
            }
            return String.valueOf(last);
        }
        return String.valueOf(value);
    }

}
