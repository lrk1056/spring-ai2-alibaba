package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 聊天请求体 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {
    private String message;
    private String sessionId;
    private String userId;

    /** 调用引擎：react-agent（默认，图编排） / chat-client（模型直连对照组） */
    private String mode;
}
