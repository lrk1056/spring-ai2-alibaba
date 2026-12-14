package com.lrk.controller;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/** 课程5：Redis 会话记忆的四个接口：流式聊天 / 历史 / 清空 / 按用户列会话。 */
@Slf4j
@RestController
@RequestMapping("/memory/redis")
public class RedisSessionMemoryController {

    @Resource(name = "sessionChatClient")
    private ChatClient sessionChatClient;

    @Resource
    private SessionService sessionService;

    /**
     * 流式多轮对话：advisor 自动读取 Redis 里的历史，回复结束后再写回事件日志。
     *
     * <p>userId 通过 SESSION_METADATA_CONTEXT_KEY 写入会话 metadata 的 principalName，
     * 首次建会话时会落库，后续就能用 /sessions 按用户查出来。
     */
    @GetMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> chatStream(@RequestParam String sessionId,
                                   @RequestParam String userId,
                                   @RequestParam String question) {
        log.info("Redis 流式聊天 sessionId={}, userId={}, question={}", sessionId, userId, question);
        return sessionChatClient.prompt()
                .user(question)
                .advisors(advisors -> advisors
                        .param(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY, sessionId)
                        .param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                                Map.of(SessionAttributes.PRINCIPAL_NAME, userId)))
                .stream()
                .content();
    }

    /** 活动视图消息：只返回真正送进模型的 USER/ASSISTANT 消息，按时间顺序。 */
    @GetMapping("/history")
    public List<Map<String, String>> history(@RequestParam String sessionId) {
        return sessionService.getActiveMessages(sessionId).stream()
                .map(this::toView)
                .toList();
    }

    /** 清空会话：SessionService.delete 会级联删除元数据和全部事件。 */
    @DeleteMapping("/clear")
    public String clear(@RequestParam String sessionId) {
        sessionService.delete(sessionId);
        log.info("已清空 Redis 会话 {}", sessionId);
        return "会话 " + sessionId + " 已清空";
    }

    /** 按用户列会话：走 Repository 的 principalName 索引（Redis Set）。 */
    @GetMapping("/sessions")
    public List<Map<String, String>> sessions(@RequestParam String userId) {
        return sessionService.findByMetadata(SessionAttributes.PRINCIPAL_NAME, userId).stream()
                .map(this::toView)
                .toList();
    }

    private Map<String, String> toView(Message message) {
        return Map.of("role", message.getMessageType().name(),
                "content", message.getText() == null ? "" : message.getText());
    }

    private Map<String, String> toView(Session session) {
        return Map.of("sessionId", session.id(),
                "createdAt", session.createdAt().toString(),
                "expiresAt", String.valueOf(session.expiresAt()),
                "principal", String.valueOf(SessionAttributes.principalName(session)));
    }
}
