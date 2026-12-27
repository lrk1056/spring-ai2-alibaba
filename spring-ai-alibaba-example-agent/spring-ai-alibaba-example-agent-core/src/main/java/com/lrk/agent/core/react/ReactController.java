package com.lrk.agent.core.react;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.lrk.agent.core.support.ChatRequest;
import com.lrk.agent.core.support.ChatResponse;
import com.lrk.agent.core.support.AgentSupport;

import java.util.UUID;

import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * 课程23：ReactAgent 对话接口。
 * <p>
 * POST /react/chat 同步返回最终回答；GET /react/chat/stream 以 SSE 方式流式返回。
 */
@RestController
@RequestMapping("/react")
@Slf4j
public class ReactController {

    private final ReactAgent reactAgent;

    public ReactController(@Qualifier("reactAgent") ReactAgent reactAgent) {
        this.reactAgent = reactAgent;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        String threadId = request.threadId() == null || request.threadId().isBlank() ? UUID.randomUUID().toString() : request.threadId();
        log.info("[ReAct] 收到对话请求，threadId={}，问题：{}", threadId, request.message());
        try {
            // 设置线程 ID 为当前请求的唯一标识符
            RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
            // 同步调用 ReactAgent 的 invokeAndGetOutput 方法，获取输出
            NodeOutput output = reactAgent.invokeAndGetOutput(request.message(), config).orElse(null);
            // 从输出中提取文本
            String answer = AgentSupport.extractText(output);
            if (AgentSupport.isApiKeyError(answer)) {
                log.warn("[API-Key] 模型鉴权失败，返回友好提示");
                return new ChatResponse(AgentSupport.API_KEY_HINT, threadId, false);
            }
            log.info("[ReAct] 回答完成，threadId={}，answer：{}", threadId, answer);
            return new ChatResponse(answer, threadId, true);
        } catch (Exception e) {
            log.error("[ReAct] 对话处理失败：{}", e.getMessage(), e);
            return new ChatResponse("处理失败：" + AgentSupport.friendlyMessage(e), threadId, false);
        }
    }

    /**
     * 流式对话（SSE）：按消息分片推送文本。
     */
    @PostMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> stream(@RequestBody ChatRequest request) throws Exception {
        String threadId = request.threadId() == null || request.threadId().isBlank() ? UUID.randomUUID().toString() : request.threadId();
        log.info("[ReAct] 收到流式对话请求，threadId={}，问题：{}", threadId, request.message());
        RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();

        // 异步处理
        return reactAgent.streamMessages(request.message(), config)
                .map(Message::getText)
                .filter(text -> text != null && !text.isBlank())
                .map(text -> AgentSupport.isApiKeyError(text) ? AgentSupport.API_KEY_HINT : text)
                .onErrorResume(e -> {
                    log.error("[ReAct] 流式对话失败：{}", e.getMessage(), e);
                    return Flux.just("处理失败：" + AgentSupport.friendlyMessage(e));
                });
    }

}
