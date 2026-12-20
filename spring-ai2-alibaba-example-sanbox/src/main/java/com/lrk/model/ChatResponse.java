package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 聊天响应体 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {
    private String message;
    private boolean success;
    private String timestamp;
    private Long processingTimeMs;

    /** 本次回答使用的引擎：react-agent / chat-client */
    private String engine;
}
