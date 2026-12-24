package com.lrk.controller;

import com.lrk.service.AuthMcpChatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AuthMcpChatService authMcpChatService;

    public AuthController(AuthMcpChatService authMcpChatService) {
        this.authMcpChatService = authMcpChatService;
    }

    /** 返回前端可选的三种鉴权模式说明 */
    @GetMapping("/modes")
    public List<Map<String, String>> modes() {
        return List.of(
                Map.of("key", "header", "label", "自定义 Header", "desc", "请求携带 token-1: yingzi-1"),
                Map.of("key", "apikey", "label", "API Key", "desc", "请求携带 X-API-Key: mycustomapikey"),
                Map.of("key", "oauth2", "label", "OAuth2", "desc", "client_credentials 获取令牌后携带 Bearer Token"));
    }

    /** 按指定鉴权模式连接 MCP Server，返回其暴露的工具列表（不经过大模型） */
    @GetMapping("/tools")
    public List<String> tools(@RequestParam(defaultValue = "header") String mode,
                              @RequestParam(defaultValue = "true") boolean authorized) {
        log.info("收到 MCP 工具列表请求，鉴权模式：{}，权限状态：{}", mode, authorized ? "有权限" : "无权限");
        return authMcpChatService.listTools(mode, authorized);
    }

    /** 按指定鉴权模式调用 MCP 工具并让 DashScope 模型组织最终回答 */
    @PostMapping("/chat")
    public Map<String, String> chat(@RequestBody ChatRequest request) {
        boolean authorized = request.authorizedOrDefault();
        log.info("收到 AI 对话请求，鉴权模式：{}，权限状态：{}，问题：{}", request.mode(), authorized ? "有权限" : "无权限", request.question());
        String answer = authMcpChatService.chat(request.mode(), request.question(), authorized);
        log.info("AI 对话请求处理完成，鉴权模式：{}，权限状态：{}，回答长度：{}", request.mode(), authorized ? "有权限" : "无权限", answer == null ? 0 : answer.length());
        return Map.of("answer", answer, "mode", request.mode());
    }

    /** 将 MCP 无权限等业务异常转成带中文 message 的响应，便于前端直接展示 */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatus(ResponseStatusException ex) {
        String message = ex.getReason() == null ? "请求失败" : ex.getReason();
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", message));
    }

    /** 前端对话请求体：mode 为 header / apikey / oauth2，authorized 区分有权限（正确凭据）与无权限（错误凭据） */
    public record ChatRequest(String mode, String question, Boolean authorized) {
        public boolean authorizedOrDefault() {
            return authorized == null || authorized;
        }
    }
}
