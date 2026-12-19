package com.lrk.controller;

import com.lrk.config.RagConfig;
import com.lrk.dto.DocumentView;
import com.lrk.dto.RagAnswer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Objects;

/**
 * 课程11：基于 ChatClient + 系统提示词 + QuestionAnswerAdvisor 的 RAG 问答。
 */
@RestController
@RequestMapping("/milvus/rag")
public class MilvusRagController {

    private final ChatClient ragChatClient;

    public MilvusRagController(ChatClient ragChatClient) {
        this.ragChatClient = ragChatClient;
    }

    /**
     * 返回 RAG 使用的系统提示词原文，方便对照「提示词约束」与检索上下文各自的作用。
     *
     * @return 系统提示词
     */
    @GetMapping("/prompt")
    public String prompt() {
        return RagConfig.SYSTEM_PROMPT;
    }

    /**
     * 同步 RAG 问答：ChatClient 先经 QuestionAnswerAdvisor 检索 Milvus，再调用 DashScope 生成答案。
     *
     * @param question 用户问题
     * @return 答案 + Advisor 本次实际命中的参考资料（qa_retrieved_documents）
     */
    @GetMapping("/chat")
    public RagAnswer chat(@RequestParam String question) {
        ChatClientResponse response = ragChatClient.prompt()
                .user(question)
                .call()
                .chatClientResponse();

        String answer = Objects.requireNonNullElse(response.chatResponse(), null) == null
                ? ""
                : Objects.toString(response.chatResponse().getResult().getOutput().getText(), "");

        Object retrieved = response.chatResponse() == null
                ? null
                : response.chatResponse().getMetadata().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);

        List<DocumentView> references = retrieved instanceof List<?> list
                ? list.stream()
                        .filter(Document.class::isInstance)
                        .map(Document.class::cast)
                        .map(DocumentView::from)
                        .toList()
                : List.of();

        return new RagAnswer(answer, references);
    }

    /**
     * 流式 RAG 问答：按 SSE 逐段返回模型输出，前端实时渲染。
     *
     * <p>流式响应只包含答案文本；命中资料由前端先调用 /milvus/search 单独展示。</p>
     *
     * @param question 用户问题
     * @return 答案文本流
     */
    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam String question) {
        return ragChatClient.prompt()
                .user(question)
                .stream()
                .content();
    }
}
