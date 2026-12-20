package com.lrk.controller;

import com.lrk.model.ChatRequest;
import com.lrk.model.ChatResponse;
import com.lrk.service.AgentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 聊天接口：与官方示例保持一致的 REST 风格（health / chat / tools / reset）。
 */
@Slf4j
@RestController
@RequestMapping("/sanbox")
public class ChatController {

    private final AgentService agentService;

    public ChatController(AgentService agentService) {
        this.agentService = agentService;
    }

    /** 健康检查 */
    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "spring-ai2-alibaba-example-sanbox",
                "timestamp", System.currentTimeMillis()
        );
    }

    /** 发送消息，由 Agent 决定调用哪些工具；mode 选择引擎，sessionId 对齐沙箱会话 */
    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        if (request.getMessage() == null || request.getMessage().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        log.info("收到聊天请求：sessionId={}, mode={}, message={}",
                request.getSessionId(), request.getMode(), request.getMessage());
        return ResponseEntity.ok(agentService.chat(request));
    }

    /** 可用工具清单 */
    @GetMapping("/tools")
    public List<Map<String, String>> tools() {
        return agentService.listTools().stream()
                .map(t -> Map.of(
                        "name", t.getName(),
                        "description", t.getDescription(),
                        "category", t.getCategory()
                ))
                .toList();
    }

    /** 重置会话：释放该会话的沙箱容器（下次提问会重新惰性创建） */
    @DeleteMapping("/reset")
    public Map<String, Object> reset(@RequestParam(required = false) String sessionId) {
        agentService.reset(sessionId);
        return Map.of("success", true, "message", "会话已重置");
    }
}
