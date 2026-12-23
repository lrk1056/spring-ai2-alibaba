package com.lrk.controller;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * 流式聊天接口：通过 SSE 逐段返回模型输出，响应头 X-Trace-Id 带回当前链路 ID。
 */
@RestController
@RequestMapping("/observability/chat")
public class ChatController {

    private final ChatClient chatClient;
    private final Tracer tracer;

    public ChatController(ChatClient chatClient, Tracer tracer) {
        this.chatClient = chatClient;
        this.tracer = tracer;
    }

    /**
     * 流式聊天接口。
     */
    @GetMapping(value = "/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> chat(@RequestParam(defaultValue = "你好，请用一句话介绍你自己") String prompt, HttpServletResponse response) {
        // 响应头 X-Trace-Id 携带当前链路 ID，前端据此到 Zipkin 查看完整调用链。
        String traceId = currentTraceId();
        if (!traceId.isEmpty()) {
            response.setHeader("X-Trace-Id", traceId);
        }
        // 自动配置的 ChatClient 已绑定 ObservationRegistry，因此埋点会随调用自动产生
        return chatClient.prompt().user(prompt).stream().content();
    }

    private String currentTraceId() {
        Span span = tracer.currentSpan();
        return span == null ? "" : span.context().traceId();
    }
}
