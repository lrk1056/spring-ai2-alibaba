package com.lrk.agent.a2aclient.support;

/**
 * 通用对话响应：response 为最终回答，success 表示是否成功，error 为失败原因（成功时为 null）。
 */
public record ChatResponse(String response, String threadId, boolean success, String error) {

    /** 成功 / 无额外错误说明时的简写构造 */
    public ChatResponse(String response, String threadId, boolean success) {
        this(response, threadId, success, null);
    }
}
