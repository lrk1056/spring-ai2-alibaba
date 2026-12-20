package com.lrk.agent.dto;

/**
 * 合规审核请求。
 *
 * @param text      待审文本
 * @param sessionId 会话 ID，留空时后端生成；同一会话可复用应用上下文
 */
public record ReviewRequest(String text, String sessionId) {
}
