package com.lrk.knowledge.controller;

import com.lrk.knowledge.dto.KnowledgeImportResult;
import com.lrk.knowledge.dto.KnowledgeQuestion;
import com.lrk.knowledge.service.CloudKnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.Objects;

/**
 * 百炼云端知识库示例：先导入文档，再基于检索结果流式问答。
 */
@Slf4j
@RestController
@RequestMapping("/bailian/knowledge")
public class CloudKnowledgeController {

    private final CloudKnowledgeService knowledgeService;

    public CloudKnowledgeController(CloudKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    /**
     * 导入课程示例 PDF 到百炼云端知识库。
     *
     * @return 写入片段数与索引名
     */
    @PostMapping("/import")
    public KnowledgeImportResult importDocuments() {
        return new KnowledgeImportResult(this.knowledgeService.importDocuments(), CloudKnowledgeService.INDEX_NAME);
    }

    /**
     * 云端知识库流式问答（POST）。
     *
     * @param question 用户问题
     * @return SSE 事件流：delta、done、error
     */
    @PostMapping(value = "/generate", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> generate(@RequestBody KnowledgeQuestion question) {
        return stream(question.message());
    }

    /**
     * 云端知识库流式问答（GET，兼容参考示例）。
     *
     * @param message 用户问题
     * @return SSE 事件流：delta、done、error
     */
    @GetMapping(value = "/generate", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> generateGet(@RequestParam(value = "message", defaultValue = "这个知识库主要讲了什么？") String message) {
        return stream(message);
    }

    private Flux<ServerSentEvent<String>> stream(String message) {
        Flux<ServerSentEvent<String>> deltas = this.knowledgeService.generate(message)
                .map(ChatResponse::getResult)
                .filter(Objects::nonNull)
                .map(result -> result.getOutput().getText())
                .filter(text -> text != null && !text.isEmpty())
                .map(text -> event("delta", text));

        Flux<ServerSentEvent<String>> done = Flux.just(event("done", ""));

        return Flux.concat(deltas, done)
                .onErrorResume(error -> {
                    log.warn("课程14云端知识库问答失败：{}", error.toString());
                    return Flux.just(event("error", "知识库问答失败，请检查文档导入状态与模型权限"));
                });
    }

    private ServerSentEvent<String> event(String name, String data) {
        return ServerSentEvent.<String>builder(data).event(name).build();
    }
}
