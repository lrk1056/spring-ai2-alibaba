package com.lrk.controller;

import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/** 课程1：同步聊天、流式聊天、日志与自定义 Advisor 演示 */
@RestController
@RequestMapping("/chat")
public class ChatController {

    @Resource(name = "chatClient")
    private ChatClient chatClient;

    @Resource(name = "customAdvisorChatClient")
    private ChatClient customAdvisorChatClient;

    /** 同步输出：call() 阻塞直到拿到完整回答 */
    @GetMapping("/sync")
    public String sync(String question) {
        return chatClient.prompt().user(question).call().content();
    }

    /** Flux 流式输出：stream() 返回逐字片段；produces 设为 text/event-stream 便于前端按 SSE 读取 */
    @GetMapping(value = "/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> stream(String question) {
        return chatClient.prompt().user(question).stream().content();
    }

    /** 流式完整响应：chatResponse() 可拿到元数据（模型名、token 用量等），这里取每次片段的文本 */
    @GetMapping(value = "/stream-response", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> streamResponse(String question) {
        return chatClient.prompt()
                .user(question)
                .stream()
                .chatResponse()
                .map(response -> {
                    ChatResponse r = response;
                    return r.getResult() != null && r.getResult().getOutput() != null
                            ? r.getResult().getOutput().getText() : "";
                })
                .filter(text -> text != null && !text.isEmpty());
    }

    /** 自定义 Advisor 演示：请求经过 MyTimingAdvisor 与 SimpleLoggerAdvisor，日志在控制台可见 */
    @GetMapping("/advisor")
    public String advisor(String question) {
        return customAdvisorChatClient.prompt().user(question).call().content();
    }
}
