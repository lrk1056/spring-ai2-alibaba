package com.lrk.controller;

import com.lrk.mapper.SessionMapper;
import com.lrk.model.SessionVo;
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
 * 课程6：集成 MySQL 的会话记忆接口。
 * <p>
 * 会话状态落在 MySQL（JdbcSessionRepository），ChatClient 只负责执行。
 * 四个接口：流式带记忆对话、查看历史、清空会话、按归属人查会话列表。
 */
@Slf4j
@RestController
@RequestMapping("/memory/mysql")
public class SessionMemoryMysqlController {

    @Resource
    private ChatClient chatClient;

    @Resource
    private SessionService sessionService;

    @Resource
    private SessionMapper sessionMapper;

    /**
     * 流式带记忆多轮对话（SSE，逐字返回）。
     * <p>
     * 同一个 sessionId 连续调用，模型能记住前面说过的话；换 sessionId 即全新对话。
     * 通过 SESSION_METADATA_CONTEXT_KEY 在首次建会话时写入 principalName 元数据，
     * 这样会话会进 AI_SESSION_INDEX 索引表，后面的 /sessions 接口就能按 userId 查到。
     */
    @GetMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> chatStream(@RequestParam("sessionId") String sessionId,
                                   @RequestParam("userId") String userId,
                                   @RequestParam("question") String question) {
        return chatClient.prompt()
                .user(question)
                .advisors(a -> {
                    // 等价于 SessionAdvisors.session(sessionId)：把会话 id 放进 advisor 上下文
                    SessionAdvisors.session(sessionId).accept(a);
                    // 首次建会话时写入归属人（principalName 是内置索引键）
                    a.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                            Map.of(SessionAttributes.PRINCIPAL_NAME, userId));
                })
                .stream()
                .content();
    }

    /**
     * 查看会话的活动视图：模型实际看到的历史消息（getActiveMessages 只给消息，不含自定义事件）。
     */
    @GetMapping("/history")
    public Object history(@RequestParam("sessionId") String sessionId) {
        List<Message> messages = sessionService.getActiveMessages(sessionId);
        return messages.stream()
                .map(m -> Map.of(
                        "role", m.getMessageType().name(),
                        "content", String.valueOf(m.getText())))
                .toList();
    }

    /**
     * 清空会话：SessionService.delete 会级联删除 AI_SESSION_EVENT / AI_SESSION_INDEX 里的关联记录。
     */
    @DeleteMapping("/clear")
    public String clear(@RequestParam("sessionId") String sessionId) {
        sessionService.delete(sessionId);
        log.info("会话 {} 已从 MySQL 删除", sessionId);
        return "会话 " + sessionId + " 已删除";
    }

    /**
     * 按归属人查会话列表：用 MyBatis-Plus Mapper 的 @Select 注解查 AI_SESSION / AI_SESSION_INDEX，
     * 而不是走 sessionService.findByMetadata，演示 ORM 直接查询持久化表。
     */
    @GetMapping("/sessions")
    public List<SessionVo> sessions(@RequestParam("userId") String userId) {
        return sessionMapper.findByUserId(userId);
    }
}
