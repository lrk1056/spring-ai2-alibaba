package com.lrk.utils;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.Optional;

/**
 * ChatResponse 取值工具：模型返回的分片可能缺少 result/output（如工具调用分片），
 * 统一在这里用 Optional 逐层展开，业务代码不再写嵌套判空。
 */
public final class ChatResponseUtil {

    private ChatResponseUtil() {
    }

    /**
     * 取分片文本；任一层为空都返回空串，调用方只需判断是否为空。
     */
    public static String textOf(ChatResponse response) {
        return Optional.ofNullable(response)
                .map(ChatResponse::getResult)
                .map(Generation::getOutput)
                .map(AssistantMessage::getText)
                .orElse("");
    }
}
