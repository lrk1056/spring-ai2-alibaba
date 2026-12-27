package com.lrk.agent.voice.event;

/**
 * 语音识别流式片段事件。
 */
public record STTChunkEvent(String type, String transcript, long timestamp) implements VoiceAgentEvent {

    public static STTChunkEvent create(String transcript) {
        return new STTChunkEvent("stt_chunk", transcript, System.currentTimeMillis());
    }

    @Override
    public String text() {
        return transcript;
    }
}
