package com.lrk.agent.voice.event;

/**
 * Agent 回答文本事件。
 */
public record AgentChunkEvent(String type, String text, long timestamp) implements VoiceAgentEvent {

    public static AgentChunkEvent create(String text) {
        return new AgentChunkEvent("agent_chunk", text, System.currentTimeMillis());
    }
}
