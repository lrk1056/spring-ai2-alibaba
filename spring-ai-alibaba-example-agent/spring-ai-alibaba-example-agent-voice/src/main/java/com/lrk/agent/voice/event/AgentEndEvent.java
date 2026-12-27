package com.lrk.agent.voice.event;

/**
 * Agent 回答结束事件（随后会触发 TTS 合成）。
 */
public record AgentEndEvent(String type, long timestamp) implements VoiceAgentEvent {

    public static AgentEndEvent create() {
        return new AgentEndEvent("agent_end", System.currentTimeMillis());
    }
}
