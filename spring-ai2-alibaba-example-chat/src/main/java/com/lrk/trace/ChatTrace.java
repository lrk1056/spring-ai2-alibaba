package com.lrk.trace;

import java.util.List;

/**
 * 课程1：一次模型调用的请求 / 响应快照，直接由 Spring 序列化为 JSON 给前端展示。
 *
 * <p>字段刻意贴近模型 HTTP 报文：messages、model、temperature、stream，以及响应文本、
 * finishReason、token 用量与耗时，方便对照 SimpleLoggerAdvisor 的控制台日志。
 */
public record ChatTrace(Request request, Response response) {

    /** 请求侧：ChatClient 最终发给模型的内容 */
    public record Request(
            String model,
            Double temperature,
            Integer maxTokens,
            boolean stream,
            List<Message> messages) {
    }

    /** 单条消息：role 为 system / user / assistant / tool */
    public record Message(String role, String content) {
    }

    /** 响应侧：完整文本 + 元数据 */
    public record Response(
            String content,
            String model,
            String finishReason,
            Usage usage,
            long elapsedMs,
            int chunks) {
    }

    /** token 用量；部分模型或流式分片可能为空 */
    public record Usage(Integer promptTokens, Integer completionTokens, Integer totalTokens) {
    }
}
