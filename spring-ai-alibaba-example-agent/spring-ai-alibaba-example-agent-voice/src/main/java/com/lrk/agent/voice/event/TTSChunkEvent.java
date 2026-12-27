package com.lrk.agent.voice.event;

import java.util.Base64;

/**
 * 语音合成音频片段事件（PCM 16k 单声道）。
 */
public record TTSChunkEvent(String type, byte[] audio, long timestamp) implements VoiceAgentEvent {

    public static TTSChunkEvent create(byte[] audio) {
        return new TTSChunkEvent("tts_chunk", audio, System.currentTimeMillis());
    }

    public String audioBase64() {
        return Base64.getEncoder().encodeToString(audio);
    }
}
