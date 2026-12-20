package com.lrk.dto;

/**
 * 语音识别结果。
 */
public record TranscriptionResult(
        /** 使用的模型 */
        String model,
        /** 识别出的文本 */
        String text,
        /** 本次识别耗时（毫秒） */
        long latencyMs) {
}
