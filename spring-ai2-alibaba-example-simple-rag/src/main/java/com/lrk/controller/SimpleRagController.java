package com.lrk.controller;

import com.lrk.dto.AskRequest;
import com.lrk.dto.IngestResult;
import com.lrk.dto.RagAnswer;
import com.lrk.dto.RetrieveRequest;
import com.lrk.dto.RetrieveResult;
import com.lrk.dto.SimpleRagMeta;
import com.lrk.service.SimpleRagService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 课程13：Redis 向量库 Simple RAG 接口。
 */
@RestController
@RequestMapping("/simple-rag")
public class SimpleRagController {

    private final SimpleRagService simpleRagService;

    public SimpleRagController(SimpleRagService simpleRagService) {
        this.simpleRagService = simpleRagService;
    }

    /** 当前模型、索引和最近一次入库状态。 */
    @GetMapping("/meta")
    public SimpleRagMeta meta() {
        return simpleRagService.meta();
    }

    /** 解析 classpath:docs 下的 MD / PDF / DOCX / TXT，分块并写入 Redis。 */
    @PostMapping("/documents/ingest")
    public IngestResult ingest() throws IOException {
        return simpleRagService.ingest();
    }

    /** 只做向量检索，不调用聊天模型。 */
    @PostMapping("/retrieve")
    public RetrieveResult retrieve(@RequestBody RetrieveRequest request) {
        return simpleRagService.retrieve(request);
    }

    /** 向量检索 + QuestionAnswerAdvisor + qwen-plus 生成。 */
    @PostMapping("/ask")
    public RagAnswer ask(@RequestBody AskRequest request) {
        return simpleRagService.ask(request);
    }

    /** 返回 RAG 使用的系统提示词，便于课程对照。 */
    @GetMapping("/prompt")
    public String prompt() {
        return simpleRagService.prompt();
    }
}
