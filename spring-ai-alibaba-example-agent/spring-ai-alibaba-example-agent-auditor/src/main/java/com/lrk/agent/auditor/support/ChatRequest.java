package com.lrk.agent.auditor.support;

/**
 * 通用对话请求：message 为用户输入，threadId 用于多轮会话记忆（为空时由服务端生成）。
 */
public record ChatRequest(String message, String threadId) {
}
