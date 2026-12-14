package com.lrk.controller;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * 课程4：内存会话记忆接口。
 * <p>
 * 同步/流式对话由 Advisor 自动读写会话历史；历史查询、清空、按用户查会话
 * 则直接用 SessionService 的核心 API。
 */
@Slf4j
@RestController
@RequestMapping("/memory")
public class SessionMemoryController {

    @Resource
    private ChatClient chatClient;

    @Resource
    private SessionService sessionService;

    /**
     * 同步带记忆对话：同一个 sessionId 多次请求，模型能看到之前的对话。
     * <p>
     * userId 通过 SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY 写入会话 metadata，
     * 归属键使用内置的 SessionAttributes.PRINCIPAL_NAME，之后可按它查某个用户的所有会话。
     * 注意：metadata 只在 Advisor 首次创建该会话时生效，已存在的会话不会被覆盖。
     */
    @GetMapping("/chat")
    public String chat(String sessionId, String question,
                       @RequestParam(required = false, defaultValue = "anonymous") String userId) {
        log.info("同步带记忆对话 sessionId={}, userId={}, question={}", sessionId, userId, question);
        return chatClient.prompt()
                .user(question)
                .advisors(SessionAdvisors.session(sessionId))
                .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                        Map.of(SessionAttributes.PRINCIPAL_NAME, userId)))
                .call()
                .content();
    }

    /**
     * 流式带记忆对话：与同步版走同样的 Advisor 链，只是把 call() 换成 stream()。
     * produces 设为 SSE，便于前端按 data: 分片逐字渲染。
     */
    @GetMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> stream(String sessionId, String question,
                               @RequestParam(required = false, defaultValue = "anonymous") String userId) {
        log.info("流式带记忆对话 sessionId={}, userId={}, question={}", sessionId, userId, question);
        return chatClient.prompt()
                .user(question)
                .advisors(SessionAdvisors.session(sessionId))
                .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                        Map.of(SessionAttributes.PRINCIPAL_NAME, userId)))
                .stream()
                .content();
    }

    /**
     * 查看会话的活动消息视图：先 findById 判断会话是否存在，再读 getActiveMessages。
     * getActiveMessages 只返回消息，不返回自定义事件与被压缩覆盖的历史。
     */
    @GetMapping("/history")
    public Object history(String sessionId) {
        var session = sessionService.findById(sessionId);
        if (session == null) {
            return Map.of("sessionId", sessionId, "exists", false, "messages", List.of());
        }
        List<Message> messages = sessionService.getActiveMessages(sessionId);
        List<String> contents = messages.stream()
                .map(m -> m.getMessageType().name() + ": " + m.getText())
                .toList();
        return Map.of("sessionId", sessionId, "exists", true,
                "messageCount", contents.size(), "messages", contents);
    }

    /**
     * 清空会话：删除会话及其全部事件（级联删除），下一次同 id 对话会重新创建。
     */
    @DeleteMapping("/clear")
    public Object clear(String sessionId) {
        log.info("清空会话 sessionId={}", sessionId);
        sessionService.delete(sessionId);
        return Map.of("sessionId", sessionId, "deleted", true);
    }

    /**
     * 按用户查会话：PRINCIPAL_NAME 是所有仓库都内置索引的元数据键，
     * 只有被索引的键才能用 findByMetadata 高效查询。
     */
    @GetMapping("/sessions")
    public Object sessions(String userId) {
        return sessionService.findByMetadata(SessionAttributes.PRINCIPAL_NAME, userId)
                .stream()
                .map(session -> Map.of("id", session.id(), "principal", userId))
                .toList();
    }
}
