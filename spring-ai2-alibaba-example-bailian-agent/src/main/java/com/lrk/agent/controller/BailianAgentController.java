package com.lrk.agent.controller;

import com.lrk.agent.dto.ComplianceMeta;
import com.lrk.agent.dto.ReviewRequest;
import com.lrk.agent.service.BailianAgentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 课程14：通过百炼应用 ID 做内容合规审核。
 *
 * <p>GET /bailian/agent/stream 保持参考示例的调用方式；
 * POST 版本用于提交长文本。</p>
 */
@Slf4j
@RestController
@RequestMapping("/bailian/agent")
public class BailianAgentController {
    private final BailianAgentService agentService;
    private final Resource promptResource;
    private final String appName;
    private final int maxChars;

    public BailianAgentController(BailianAgentService agentService,
                                  @Value("classpath:prompts/compliance-review.md") Resource promptResource,
                                  @Value("${course.compliance.app-name}") String appName,
                                  @Value("${course.compliance.max-chars:20000}") int maxChars) {
        this.agentService = agentService;
        this.promptResource = promptResource;
        this.appName = appName;
        this.maxChars = maxChars;
    }

    /**
     * 查询应用元数据。
     *
     * @return 应用名称、应用 ID、流式接口地址和单次文本上限
     */
    @GetMapping("/meta")
    public ComplianceMeta meta() {
        return new ComplianceMeta(this.appName, this.agentService.appId(), "GET/POST /bailian/agent/stream", this.maxChars);
    }

    /**
     * 读取应用提示词的本地展示副本。实际审核规则以百炼应用内的配置为准。
     *
     * @return Markdown 格式的提示词文本
     */
    @GetMapping(value = "/prompt", produces = MediaType.TEXT_PLAIN_VALUE + ";charset=UTF-8")
    public String prompt() throws IOException {
        return this.promptResource.getContentAsString(StandardCharsets.UTF_8);
    }

    /**
     * GET 方式流式审核，兼容参考示例的调用形式。
     *
     * @param message   待审文本
     * @param sessionId 会话 ID，留空时由服务端生成
     * @return SSE 事件流：meta、delta、done、error
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> streamGet(
            @RequestParam(value = "message", defaultValue = "") String message,
            @RequestParam(value = "sessionId", required = false) String sessionId) {
        return stream(message, sessionId);
    }

    /**
     * POST 方式流式审核，适合提交较长文本。
     *
     * @param request 待审文本与会话 ID
     * @return SSE 事件流：meta、delta、done、error
     */
    @PostMapping(value = "/stream", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> streamPost(@RequestBody ReviewRequest request) {
        return stream(request.text(), request.sessionId());
    }

    /**
     * 直接返回应用文本流，不包装 SSE 事件。
     *
     * @param message 待审文本
     * @return 应用返回的文本流
     */
    @GetMapping("/stream-raw")
    public Flux<String> streamRaw(@RequestParam(value = "message", defaultValue = "你好，请审核这段文本。") String message) {
        return this.agentService.streamRaw(message);
    }

    private Flux<ServerSentEvent<String>> stream(String text, String requestedSessionId) {
        String sessionId = this.agentService.sessionId(requestedSessionId);
        long startedAt = System.currentTimeMillis();

        Flux<ServerSentEvent<String>> meta = Flux.just(event("meta", sessionId));
        Flux<ServerSentEvent<String>> body = this.agentService.stream(text, sessionId).map(chunk -> event("delta", chunk));
        Flux<ServerSentEvent<String>> done = Flux.defer(() -> Flux.just(event("done", String.valueOf(System.currentTimeMillis() - startedAt))));
        return Flux.concat(meta, body, done)
                .onErrorResume(error -> {
                    log.warn("百炼合规审核调用失败，sessionId={}，原因={}", sessionId, error.toString());
                    return Flux.just(event("error", errorMessage(error)));
                });
    }

    private ServerSentEvent<String> event(String name, String data) {
        return ServerSentEvent.builder(data).event(name).build();
    }

    private String errorMessage(Throwable error) {
        if (error instanceof WebClientResponseException ex) {
            return switch (ex.getStatusCode().value()) {
                case 401 -> "API Key 无效，请检查 AI_DASHSCOPE_API_KEY";
                case 403 -> "当前 API Key 无权调用该应用";
                case 429 -> "调用频率或额度受限，请稍后重试";
                default -> "百炼应用调用失败，HTTP " + ex.getStatusCode().value();
            };
        }
        return "百炼应用调用失败，请查看后端日志";
    }
}
