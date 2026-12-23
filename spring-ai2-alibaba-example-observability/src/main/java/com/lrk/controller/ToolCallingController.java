package com.lrk.controller;

import com.lrk.service.WeatherService;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * 工具调用接口：模型按需调用本地天气工具，整条“模型调用 + 工具调用”链路会出现在同一 trace 下。
 */
@RestController
@RequestMapping("/observability/tools")
public class ToolCallingController {

    private final ChatClient chatClient;

    private final WeatherService weatherService;

    private final Tracer tracer;

    public ToolCallingController(ChatClient chatClient, WeatherService weatherService, Tracer tracer) {
        this.chatClient = chatClient;
        this.weatherService = weatherService;
        this.tracer = tracer;
    }

    /**
     * 工具调用接口：模型根据问题自主决定是否调用天气工具，同样以 SSE 流式返回答案。
     *
     * @param prompt   用户问题，默认询问杭州天气
     * @param response 用于写入 X-Trace-Id 响应头
     * @return 模型逐段输出的文本流
     */
    @GetMapping(value = "/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> chat(@RequestParam(defaultValue = "杭州今天天气怎么样？") String prompt,  HttpServletResponse response) {
        // 流式接口先写响应头，前端可以从首包拿到 traceId
        Span span = tracer.currentSpan();
        if (span != null) {
            response.setHeader("X-Trace-Id", span.context().traceId());
        }

        // 用 FunctionToolCallback 把普通方法包装成模型可调用的工具：
        FunctionToolCallback<WeatherService.WeatherRequest, String> weatherTool = FunctionToolCallback
                .builder("getWeatherService", weatherService::getWeather)
                .description("查询指定城市的当天天气，入参为城市名 city")
                .inputType(WeatherService.WeatherRequest.class)
                .build();
        return chatClient.prompt()
                .user(prompt)
                .tools(weatherTool)
                .stream()
                .content();
    }
}
