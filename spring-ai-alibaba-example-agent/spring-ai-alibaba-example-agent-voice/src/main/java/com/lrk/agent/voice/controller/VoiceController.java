package com.lrk.agent.voice.controller;

import lombok.extern.slf4j.Slf4j;
import com.lrk.agent.voice.support.ChatRequest;
import com.lrk.agent.voice.support.ChatResponse;
import com.lrk.agent.voice.support.AgentSupport;
import com.lrk.agent.voice.event.TTSChunkEvent;
import com.lrk.agent.voice.event.VoiceAgentEvent;
import com.lrk.agent.voice.service.VoiceAgentService;
import com.lrk.agent.voice.service.VoiceFrameworkPipeline;
import com.lrk.agent.voice.service.VoiceSdkPipeline;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * 课程31：语音助手 REST 接口（框架事件流版 + DashScope SDK 版：文本对话 + 语音合成试听），WebSocket 实时链路见 VoiceWebSocketHandler。
 */
@RestController
@RequestMapping("/voice")
@Slf4j
public class VoiceController {

    private final VoiceAgentService voiceAgentService;
    private final VoiceFrameworkPipeline frameworkPipeline;
    private final VoiceSdkPipeline sdkPipeline;

    @Value("${spring.ai.dashscope.api-key:}")
    private String apiKey;

    @Value("${voice.stt.model:fun-asr-realtime}")
    private String sttModel;

    @Value("${voice.framework.tts-model:qwen-audio-3.1-tts-flash}")
    private String frameworkTtsModel;

    @Value("${voice.sdk.tts-model:cosyvoice-v3-flash}")
    private String sdkTtsModel;

    public VoiceController(VoiceAgentService voiceAgentService, VoiceFrameworkPipeline frameworkPipeline, VoiceSdkPipeline sdkPipeline) {
        this.voiceAgentService = voiceAgentService;
        this.frameworkPipeline = frameworkPipeline;
        this.sdkPipeline = sdkPipeline;
    }

    /**
     * 服务状态：前端展示两套语音实现的可用接口与密钥配置情况。
     */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("apiKeyConfigured", apiKey != null && !apiKey.isBlank());
        status.put("framework", Map.of(
                "chat", "/voice/framework/chat",
                "tts", "/voice/framework/tts",
                "websocket", "/ws/voice/framework",
                "description", "框架事件流版：TranscriptionModel（" + sttModel + "）+ ReactAgent + TextToSpeechModel（" + frameworkTtsModel + "）"));
        status.put("sdk", Map.of(
                "chat", "/voice/sdk/chat",
                "tts", "/voice/sdk/tts",
                "websocket", "/ws/voice/sdk",
                "description", "DashScope SDK 版：Recognition（" + sttModel + "）+ SpeechSynthesizer（" + sdkTtsModel + "）"));
        status.put("bookings", List.of("0001 张三 CA1234 北京→上海", "0002 李四 MU5678 上海→广州"));
        log.info("[Voice] 返回语音服务状态，apiKeyConfigured={}", status.get("apiKeyConfigured"));
        return status;
    }

    /**
     * 课程31：框架事件流版文本对话。
     */
    @PostMapping("/framework/chat")
    public ChatResponse frameworkChat(@RequestBody ChatRequest request) {
        return doChat("framework", request);
    }

    /**
     * 课程31：框架事件流版语音合成（返回 PCM 16k base64）。
     */
    @PostMapping("/framework/tts")
    public TtsResponse frameworkTts(@RequestBody TtsRequest request) {
        return collectAudio("framework", frameworkPipeline.synthesize(request.text()));
    }




    /**
     * 课程31：DashScope SDK 版文本对话。
     */
    @PostMapping("/sdk/chat")
    public ChatResponse sdkChat(@RequestBody ChatRequest request) {
        return doChat("sdk", request);
    }

    /**
     * 课程31：DashScope SDK 版语音合成（返回 PCM 16k base64）。
     */
    @PostMapping("/sdk/tts")
    public TtsResponse sdkTts(@RequestBody TtsRequest request) {
        return collectAudio("sdk", sdkPipeline.synthesize(request.text()));
    }

    private ChatResponse doChat(String mode, ChatRequest request) {
        if (request.message() == null || request.message().isBlank()) {
            return new ChatResponse(null, null, false, "消息不能为空");
        }
        String threadId = request.threadId() == null || request.threadId().isBlank() ? UUID.randomUUID().toString() : request.threadId();
        log.info("[Voice-{}] 收到文本对话请求，threadId={}，消息：{}", mode, threadId, request.message());
        try {
            String answer = voiceAgentService.chatSync(threadId, request.message());
            if (AgentSupport.isApiKeyError(answer)) {
                return new ChatResponse(null, threadId, false, AgentSupport.API_KEY_HINT);
            }
            log.info("[Voice-{}] 回答完成，threadId={}，长度：{}", mode, threadId, answer.length());
            return new ChatResponse(answer, threadId, true, null);
        } catch (Exception e) {
            log.error("[Voice-{}] 对话失败：{}", mode, e.getMessage(), e);
            return new ChatResponse(null, threadId, false, AgentSupport.friendlyMessage(e));
        }
    }

    /**
     * 收集语音合成事件流中的音频数据，返回 PCM 16k base64 字符串。
     *
     * @param mode 模式：framework / sdk
     * @param events 事件流
     * @return
     */
    private TtsResponse collectAudio(String mode, Flux<VoiceAgentEvent> events) {
        try {
            List<VoiceAgentEvent> list = events.collectList().block();
            byte[] audio = new byte[0];
            if (list != null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                for (VoiceAgentEvent event : list) {
                    if (event instanceof TTSChunkEvent tts && tts.audio() != null) {
                        out.writeBytes(tts.audio());
                    }
                }
                audio = out.toByteArray();
            }
            log.info("[Voice-{}] 语音合成完成，输出 {} 字节 PCM", mode, audio.length);
            return new TtsResponse(Base64.getEncoder().encodeToString(audio), "pcm", 16000, true, null);
        } catch (Exception e) {
            log.error("[Voice-{}] 语音合成失败：{}", mode, e.getMessage(), e);
            return new TtsResponse(null, "pcm", 16000, false, AgentSupport.friendlyMessage(e));
        }
    }

    public record TtsRequest(String text) {
    }

    public record TtsResponse(String audioBase64, String format, int sampleRate, boolean success, String error) {
    }
}
