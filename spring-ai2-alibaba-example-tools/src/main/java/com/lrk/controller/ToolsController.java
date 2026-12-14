package com.lrk.controller;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * 工具调用演示接口：接口只接收自然语言问题，由模型自行决定是否调用工具、调用哪个工具。
 */
@Slf4j
@RestController
@RequestMapping("/tools")
public class ToolsController {

    @Resource
    private ChatClient chatClient;

    /** 天气问题，例如：北京天气怎么样 */
    @GetMapping("/weather")
    public String weather(@RequestParam String question) {
        return ask(question);
    }

    /** /tools/weather 的流式版本 */
    @GetMapping(value = "/weather/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> weatherStream(@RequestParam String question) {
        return askStream(question);
    }

    /** 日期问题，例如：现在几点了 */
    @GetMapping("/date")
    public String date(@RequestParam String question) {
        return ask(question);
    }

    /** /tools/date 的流式版本 */
    @GetMapping(value = "/date/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> dateStream(@RequestParam String question) {
        return askStream(question);
    }

    /** 订单问题，例如：查订单 SO001 */
    @GetMapping("/order")
    public String order(@RequestParam String question) {
        return ask(question);
    }

    /** /tools/order 的流式版本 */
    @GetMapping(value = "/order/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> orderStream(@RequestParam String question) {
        return askStream(question);
    }

    /**
     * 统一调用入口：ChatClient 内部自动执行"模型请求工具 -> Java 执行工具 -> 结果回模型"的循环，
     * content() 拿到的是模型看过工具结果之后的最终回答。
     */
    private String ask(String question) {
        log.info("收到问题：{}", question);
        return chatClient.prompt()
                .user(question)
                .call()
                .content();
    }

    /** 流式调用入口：工具调用循环仍由 ChatClient 自动完成，最终文本分片返回 */
    private Flux<String> askStream(String question) {
        log.info("收到流式问题：{}", question);
        return chatClient.prompt()
                .user(question)
                .stream()
                .content();
    }
}
