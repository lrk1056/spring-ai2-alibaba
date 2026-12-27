package com.lrk.agent.voice.service;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.dashscope.audio.transcription.DashScopeAudioTranscriptionOptions;
import com.alibaba.cloud.ai.dashscope.audio.tts.DashScopeAudioSpeechOptions;
import com.lrk.agent.voice.event.AgentEndEvent;
import com.lrk.agent.voice.event.STTChunkEvent;
import com.lrk.agent.voice.event.STTOutputEvent;
import com.lrk.agent.voice.event.TTSChunkEvent;
import com.lrk.agent.voice.event.VoiceAgentEvent;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.audio.transcription.AudioTranscriptionPrompt;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponse;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.audio.tts.TextToSpeechModel;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.audio.tts.TextToSpeechResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * 课程31：框架事件流版语音流水线 —— STT -> Agent -> TTS。
 * <p>
 * 使用 Spring AI Alibaba DashScope starter 自动装配的 TranscriptionModel（识别：fun-asr-realtime）
 * 与 TextToSpeechModel（合成：qwen-audio-3.1-tts-flash），
 * 把每一步都转换为 VoiceAgentEvent 事件流，便于通过 WebSocket 推送给前端。
 */
@Component
@Slf4j
public class VoiceFrameworkPipeline {

    private final VoiceAgentService agentService;
    private final TextToSpeechModel ttsModel;
    private final TranscriptionModel sttModel;

    @Value("${voice.stt.model:fun-asr-realtime}")
    private String sttModelName;

    @Value("${voice.framework.tts-model:qwen-audio-3.1-tts-flash}")
    private String ttsModelName;

    @Value("${voice.framework.tts-voice:longanhuan_v3.1}")
    private String ttsVoiceName;

    public VoiceFrameworkPipeline(TranscriptionModel sttModel, VoiceAgentService agentService, TextToSpeechModel ttsModel) {
        this.sttModel = sttModel;
        this.agentService = agentService;
        this.ttsModel = ttsModel;
    }

    /**
     * 音频（PCM 16k 单声道）-> 识别文本 -> Agent 回答 -> 合成语音。
     */
    public Flux<VoiceAgentEvent> processAudio(byte[] audioInput, String threadId) {
        log.info("[Voice-Framework] 开始语音流水线，threadId={}，音频字节数：{}", threadId, audioInput.length);
        AtomicReference<String> sttBuffer = new AtomicReference<>("");
        AtomicReference<StringBuilder> agentBuffer = new AtomicReference<>(new StringBuilder());

        return transcribe(audioInput)
                .map(response -> {
                    String chunk = response.getResult() == null ? "" : response.getResult().getOutput();
                    sttBuffer.set(chunk == null ? "" : chunk);
                    return (VoiceAgentEvent) STTChunkEvent.create(sttBuffer.get());
                })
                .concatWith(Flux.defer(() -> {
                    String fullStt = sttBuffer.get();
                    if (fullStt.isBlank()) {
                        return Flux.empty();
                    }
                    log.info("[Voice-Framework] 识别完成：{}", fullStt);
                    return Flux.concat(
                            Flux.just((VoiceAgentEvent) STTOutputEvent.create(fullStt)),
                            agentService.chat(threadId, fullStt)
                    );
                }))
                .flatMap(event -> afterAgentEvent(event, agentBuffer))
                .doOnComplete(() -> log.info("[Voice-Framework] 语音流水线完成，threadId={}", threadId))
                .doOnError(e -> log.error("[Voice-Framework] 语音流水线失败：{}", e.getMessage(), e));
    }

    /**
     * 纯文本输入（前端文字框或测试用）-> Agent 回答 -> 合成语音。
     */
    public Flux<VoiceAgentEvent> processText(String text, String threadId) {
        log.info("[Voice-Framework] 文本输入流水线，threadId={}，文本：{}", threadId, text);
        AtomicReference<StringBuilder> agentBuffer = new AtomicReference<>(new StringBuilder());
        return agentService.chat(threadId, text).flatMap(event -> afterAgentEvent(event, agentBuffer));
    }

    /**
     * 只做语音合成（供 REST 接口 / 前端试听使用）。
     */
    public Flux<VoiceAgentEvent> synthesize(String text) {
        if (text == null || text.isBlank()) {
            return Flux.empty();
        }
        log.info("[Voice-Framework] 开始合成语音，文本：{}", text);
        return ttsModel.stream(new TextToSpeechPrompt(text, DashScopeAudioSpeechOptions.builder()
                        .model(ttsModelName)
                        .voice(ttsVoiceName)
                        .format("pcm")
                        .sampleRate(16000)
                        .build()))
                .subscribeOn(Schedulers.boundedElastic())
                .map(response -> {
                    byte[] audio = response.getResult() == null ? null : response.getResult().getOutput();
                    return audio == null || audio.length == 0 ? null : (VoiceAgentEvent) TTSChunkEvent.create(audio);
                })
                .filter(e -> e != null);
    }

    private Flux<VoiceAgentEvent> afterAgentEvent(VoiceAgentEvent event, AtomicReference<StringBuilder> agentBuffer) {
        if (event instanceof AgentEndEvent) {
            String fullText = agentBuffer.get().toString();
            agentBuffer.set(new StringBuilder());
            if (!fullText.isBlank()) {
                log.info("[Voice-Framework] Agent 回答完成，开始合成语音，长度：{}", fullText.length());
                return Flux.concat(Flux.just(event), synthesize(fullText));
            }
        }
        if (event.text() != null) {
            agentBuffer.get().append(event.text());
        }
        return Flux.just(event);
    }

    private Flux<AudioTranscriptionResponse> transcribe(byte[] audioInput) {
        ByteArrayResource resource = new ByteArrayResource(audioInput);
        AudioTranscriptionPrompt prompt = new AudioTranscriptionPrompt(resource,
                DashScopeAudioTranscriptionOptions.builder()
                        .model(sttModelName)
                        .format("pcm")
                        .sampleRate(16000)
                        .build());
        return sttModel.stream(prompt).subscribeOn(Schedulers.boundedElastic());
    }
}
