package com.lrk.agent.voice.event;

/**
 * 语音识别最终结果事件。
 */
public record STTOutputEvent(String type, String transcript, long timestamp) implements VoiceAgentEvent {

    public static STTOutputEvent create(String transcript) {
        return new STTOutputEvent("stt_output", transcript, System.currentTimeMillis());
    }

    @Override
    public String text() {
        return transcript;
    }
}
