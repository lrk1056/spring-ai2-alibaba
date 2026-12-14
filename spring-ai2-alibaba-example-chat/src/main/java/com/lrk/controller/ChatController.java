package com.lrk.controller;

import cn.hutool.core.util.StrUtil;
import com.lrk.advisor.TraceCaptureAdvisor;
import com.lrk.trace.ChatTrace;
import com.lrk.utils.ChatResponseUtil;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import tools.jackson.databind.json.JsonMapper;

/**
 * 课程1：同步聊天、流式聊天、日志与自定义 Advisor 演示
 */
@RestController
@RequestMapping("/chat")
public class ChatController {

    /** Boot 4 默认 Jackson 3（包名 tools.jackson），这里显式建一个 mapper 把快照写成 SSE 的 JSON 字符串 */
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @Resource
    private ChatClient chatClient;

    @Resource
    private ChatClient customAdvisorChatClient;

    /**
     * 同步输出：call() 阻塞直到拿到完整回答
     */
    @GetMapping("/sync")
    public String sync(String question) {
        return chatClient.prompt().user(question).call().content();
    }

    /**
     * Flux 流式输出：stream() 返回逐字片段；produces 设为 text/event-stream 便于前端按 SSE 读取
     */
    @GetMapping(value = "/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> stream(String question) {
        return chatClient.prompt().user(question).stream().content();
    }

    /**
     * 流式完整响应：chatResponse() 可拿到元数据（模型名、token 用量等），这里取每次片段的文本
     */
    @GetMapping(value = "/stream-response", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> streamResponse(String question) {
        return chatClient.prompt()
                .user(question)
                .stream()
                .chatResponse()
                .map(ChatResponseUtil::textOf)
                .filter(StrUtil::isNotEmpty);
    }

    /**
     * 原始 ChatResponse 流：直接把 Spring AI 的 ChatResponse 以 SSE JSON 下发，
     * 前端可解析文本、finishReason、usage 等字段。
     * 注意：ChatResponse 只包含响应，不包含本次请求的 Prompt；请求侧需由调用方记录。
     */
    @GetMapping(value = "/stream-chat-response", produces = "text/event-stream;charset=UTF-8")
    public Flux<ChatResponse> streamChatResponse(String question) {
        return chatClient.prompt().user(question).stream().chatResponse();
    }

    /**
     * 自定义 Advisor 演示：请求经过 MyTimingAdvisor 与 SimpleLoggerAdvisor，日志在控制台可见
     */
    @GetMapping("/advisor")
    public String advisor(String question) {
        return customAdvisorChatClient.prompt().user(question).call().content();
    }

    /**
     * 请求 / 响应 JSON 快照（同步）：把 SimpleLoggerAdvisor 打日志的内容变成页面可展示的数据。
     * 返回体同时包含完整回答（response.content），前端无需再调 /chat/sync。
     */
    @GetMapping("/trace")
    public ChatTrace trace(String question) {
        TraceCaptureAdvisor advisor = new TraceCaptureAdvisor();
        chatClient.prompt().user(question).advisors(advisor).call().chatResponse();
        return advisor.snapshot();
    }

    /**
     * 请求 / 响应 JSON 快照（流式）：分片用 event: chunk 下发，结束后补一条 event: trace 携带完整报文。
     * SseEmitter 支持命名事件，普通 Flux 只能发默认的 message 事件。
     */
    @GetMapping(value = "/trace/stream", produces = "text/event-stream;charset=UTF-8")
    public SseEmitter traceStream(String question) {
        SseEmitter emitter = new SseEmitter(0L);
        TraceCaptureAdvisor advisor = new TraceCaptureAdvisor();
        Disposable subscription = chatClient.prompt()
                .user(question)
                .advisors(advisor)
                .stream()
                .chatResponse()
                .subscribe(response -> {
                    String text = ChatResponseUtil.textOf(response);
                    if (StrUtil.isEmpty(text)) {
                        return;
                    }
                    try {
                        emitter.send(SseEmitter.event().name("chunk").data(text));
                    } catch (Exception e) {
                        emitter.completeWithError(e);
                    }
                }, emitter::completeWithError, () -> {
                    try {
                        emitter.send(SseEmitter.event().name("trace").data(JSON_MAPPER.writeValueAsString(advisor.snapshot())));
                        emitter.complete();
                    } catch (Exception e) {
                        emitter.completeWithError(e);
                    }
                });
        emitter.onCompletion(subscription::dispose);
        emitter.onTimeout(subscription::dispose);
        emitter.onError(error -> subscription.dispose());
        return emitter;
    }
}
