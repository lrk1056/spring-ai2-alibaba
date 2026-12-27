package com.lrk.agent.voice.websocket;

import lombok.extern.slf4j.Slf4j;
import com.lrk.agent.voice.event.AgentChunkEvent;
import com.lrk.agent.voice.event.AgentEndEvent;
import com.lrk.agent.voice.event.STTChunkEvent;
import com.lrk.agent.voice.event.STTOutputEvent;
import com.lrk.agent.voice.event.TTSChunkEvent;
import com.lrk.agent.voice.event.VoiceAgentEvent;
import com.lrk.agent.voice.service.VoiceFrameworkPipeline;
import com.lrk.agent.voice.service.VoiceSdkPipeline;

import java.nio.ByteBuffer;

import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

/**
 * 语音助手 WebSocket 处理器（同时服务 /ws/voice/framework 与 /ws/voice/sdk）。
 * <p>
 * 协议：
 * - 文本帧：直接发送用户文本（例如「查一下预订 0001」），服务端走 文本 -> Agent -> TTS 流水线；
 * - 二进制帧：发送 PCM 16k 单声道音频字节，服务端走 STT -> Agent -> TTS 流水线；
 * - 服务端统一以 JSON 文本帧推送事件：
 * {"type":"stt_chunk"} / {"type":"stt_output","transcript":...} / {"type":"agent_chunk","text":...}
 * / {"type":"agent_end"} / {"type":"tts_chunk","audio":"<base64>","format":"pcm","sampleRate":16000}
 * / {"type":"error","message":...}
 */
@Slf4j
public class VoiceWebSocketHandler extends AbstractWebSocketHandler {

    private final String mode;
    private final VoiceFrameworkPipeline frameworkPipeline;
    private final VoiceSdkPipeline sdkPipeline;

    public VoiceWebSocketHandler(String mode, VoiceFrameworkPipeline frameworkPipeline, VoiceSdkPipeline sdkPipeline) {
        this.mode = mode;
        this.frameworkPipeline = frameworkPipeline;
        this.sdkPipeline = sdkPipeline;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.info("[Voice-{}] WebSocket 已连接，sessionId={}", mode, session.getId());
        sendJson(session, "{\"type\":\"connected\",\"mode\":\"" + mode + "\"}");
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("[Voice-{}] WebSocket 已关闭，sessionId={}，状态：{}", mode, session.getId(), status);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String text = message.getPayload();
        log.info("[Voice-{}] 收到文本消息，sessionId={}，内容：{}", mode, session.getId(), text);
        if (text == null || text.isBlank()) {
            return;
        }
        Flux<VoiceAgentEvent> events = "sdk".equals(mode) ? sdkPipeline.processText(text, session.getId()) : frameworkPipeline.processText(text, session.getId());
        subscribeAndSend(session, events);
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        ByteBuffer buffer = message.getPayload();
        byte[] audio = new byte[buffer.remaining()];
        buffer.get(audio);
        log.info("[Voice-{}] 收到音频消息，sessionId={}，字节数：{}", mode, session.getId(), audio.length);
        if (audio.length == 0) {
            return;
        }
        Flux<VoiceAgentEvent> events = "sdk".equals(mode) ? sdkPipeline.processAudio(audio, session.getId()) : frameworkPipeline.processAudio(audio, session.getId());
        subscribeAndSend(session, events);
    }

    private void subscribeAndSend(WebSocketSession session, Flux<VoiceAgentEvent> events) {
        Disposable disposable = events.subscribe(
                event -> sendJson(session, toJson(event)),
                error -> {
                    log.error("[Voice-{}] 流水线异常：{}", mode, error.getMessage(), error);
                    sendJson(session, "{\"type\":\"error\",\"message\":\"" + escape(error.getMessage()) + "\"}");
                },
                () -> log.info("[Voice-{}] 事件流推送完成，sessionId={}", mode, session.getId())
        );
        Runtime.getRuntime().addShutdownHook(new Thread(disposable::dispose));
    }

    private void sendJson(WebSocketSession session, String json) {
        if (!session.isOpen()) {
            return;
        }
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(json));
            }
        } catch (Exception e) {
            log.error("[Voice-{}] 发送 WebSocket 消息失败：{}", mode, e.getMessage(), e);
        }
    }

    /**
     * 手动拼接事件 JSON，避免依赖具体 JSON 库版本。
     */
    private String toJson(VoiceAgentEvent event) {
        long ts = event.timestamp();
        if (event instanceof STTChunkEvent e) {
            return "{\"type\":\"stt_chunk\",\"transcript\":\"" + escape(e.transcript()) + "\",\"timestamp\":" + ts + "}";
        }
        if (event instanceof STTOutputEvent e) {
            return "{\"type\":\"stt_output\",\"transcript\":\"" + escape(e.transcript()) + "\",\"timestamp\":" + ts + "}";
        }
        if (event instanceof AgentChunkEvent e) {
            return "{\"type\":\"agent_chunk\",\"text\":\"" + escape(e.text()) + "\",\"timestamp\":" + ts + "}";
        }
        if (event instanceof AgentEndEvent) {
            return "{\"type\":\"agent_end\",\"timestamp\":" + ts + "}";
        }
        if (event instanceof TTSChunkEvent e) {
            return "{\"type\":\"tts_chunk\",\"audio\":\"" + e.audioBase64() + "\",\"format\":\"pcm\",\"sampleRate\":16000,\"timestamp\":" + ts + "}";
        }
        return "{\"type\":\"" + escape(event.type()) + "\",\"timestamp\":" + ts + "}";
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
