package com.lrk.controller;

import com.lrk.model.ChatResult;
import com.lrk.model.ObservationEvent;
import com.lrk.observation.ObservationEventStore;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 自定义 ObservationHandler 演示接口：
 * 1. GET /custom/observation/chat?message=hi 同步聊天，过程中 CustomerObservationHandler 会收到 onStart / onStop；
 * 2. GET /observability/observation/events 供前端轮询查看最近捕获的观测事件。
 */
@RestController
public class CustomObservationController {

    private final ChatClient chatClient;
    private final Tracer tracer;
    private final ObservationEventStore eventStore;

    public CustomObservationController(ChatClient chatClient, Tracer tracer, ObservationEventStore eventStore) {
        this.chatClient = chatClient;
        this.tracer = tracer;
        this.eventStore = eventStore;
    }

    /**
     * 同步聊天接口：用于观察 CustomerObservationHandler 的 onStart / onStop 生命周期。
     * <p>
     * 调用期间产生的 ChatModelObservationContext 会被自定义 Handler 捕获，
     * 返回体带回 traceId，便于与事件列表、Zipkin 链路对应。
     *
     * @param message 用户消息
     * @return 模型回答、traceId 与端到端耗时
     */
    @GetMapping("/custom/observation/chat")
    public ChatResult chat(@RequestParam(defaultValue = "你好") String message) {
        long start = System.currentTimeMillis();
        // .call() 阻塞式调用；期间模型的 Observation 自动触发自定义 Handler
        String answer = chatClient.prompt().user(message).call().content();
        return new ChatResult(answer, currentTraceId(), System.currentTimeMillis() - start);
    }

    /**
     * 查询最近捕获的观测事件，供前端轮询展示 Handler 生命周期。
     *
     * @param limit 最多返回的事件条数，默认 50（存储上限 100 条）
     * @return 按时间正序排列的事件列表（前端可自行倒序展示）
     */
    @GetMapping("/observability/observation/events")
    public List<ObservationEvent> events(@RequestParam(defaultValue = "50") int limit) {
        return eventStore.recent(limit);
    }

    private String currentTraceId() {
        Span span = tracer.currentSpan();
        return span == null ? "" : span.context().traceId();
    }
}
