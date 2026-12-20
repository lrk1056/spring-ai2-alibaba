package com.lrk.dto;

/**
 * 语音合成结果。
 */
public record TtsResult(
        /** 使用的模型 */
        String model,
        /** 合成音频的临时 URL，可直接播放或下载 */
        String audioUrl,
        /** 音色 */
        String voice,
        /** 本次合成耗时（毫秒） */
        long latencyMs) {
}
