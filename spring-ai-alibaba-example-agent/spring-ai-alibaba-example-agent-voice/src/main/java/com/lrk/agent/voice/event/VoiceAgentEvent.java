package com.lrk.agent.voice.event;

/**
 * 语音助手流水线事件标记接口。
 */
public interface VoiceAgentEvent {

    /** 事件类型：stt_chunk / stt_output / agent_chunk / agent_end / tts_chunk */
    String type();

    long timestamp();

    /** 事件附带文本（stt/agent 类事件使用） */
    default String text() {
        return null;
    }

    /** 事件附带音频字节（tts_chunk 使用） */
    default byte[] audio() {
        return null;
    }
}
