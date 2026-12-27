package com.lrk.agent.voice.service;

import lombok.extern.slf4j.Slf4j;
import com.lrk.agent.voice.event.AgentEndEvent;
import com.lrk.agent.voice.event.STTChunkEvent;
import com.lrk.agent.voice.event.STTOutputEvent;
import com.lrk.agent.voice.event.VoiceAgentEvent;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * 课程31：DashScope SDK 版语音流水线 —— 识别/合成直接调用 dashscope-sdk-java，Agent 仍复用 ReactAgent。
 */
@Component
@Slf4j
public class VoiceSdkPipeline {

    private final VoiceAgentService agentService;
    private final DashScopeSdkSpeechService sdkSpeechService;

    public VoiceSdkPipeline(VoiceAgentService agentService, DashScopeSdkSpeechService sdkSpeechService) {
        this.agentService = agentService;
        this.sdkSpeechService = sdkSpeechService;
    }

    /**
     * 音频（PCM 16k）-> SDK 识别 -> Agent -> SDK 合成。
     */
    public Flux<VoiceAgentEvent> processAudio(byte[] audioInput, String threadId) {
        log.info("[Voice-SDK] 开始语音流水线，threadId={}，音频字节数：{}", threadId, audioInput.length);
        return Mono.fromCallable(() -> sdkSpeechService.transcribe(audioInput))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(sttText -> {
                    if (sttText == null || sttText.isBlank()) {
                        return Flux.just((VoiceAgentEvent) STTOutputEvent.create(""));
                    }
                    return Flux.concat(
                            Flux.just((VoiceAgentEvent) STTChunkEvent.create(sttText)),
                            Flux.just((VoiceAgentEvent) STTOutputEvent.create(sttText)),
                            processAgentText(sttText, threadId)
                    );
                })
                .doOnComplete(() -> log.info("[Voice-SDK] 语音流水线完成，threadId={}", threadId))
                .doOnError(e -> log.error("[Voice-SDK] 语音流水线失败：{}", e.getMessage(), e));
    }

    /**
     * 文本输入 -> Agent -> SDK 合成。
     */
    public Flux<VoiceAgentEvent> processText(String text, String threadId) {
        log.info("[Voice-SDK] 文本输入流水线，threadId={}，文本：{}", threadId, text);
        return processAgentText(text, threadId);
    }

    /**
     * 只做语音合成（REST 试听使用）。
     */
    public Flux<VoiceAgentEvent> synthesize(String text) {
        return sdkSpeechService.synthesize(text);
    }

    private Flux<VoiceAgentEvent> processAgentText(String text, String threadId) {
        AtomicReference<StringBuilder> agentBuffer = new AtomicReference<>(new StringBuilder());
        return agentService.chat(threadId, text)
                .flatMap(event -> {
                    if (event instanceof AgentEndEvent) {
                        String fullText = agentBuffer.get().toString();
                        agentBuffer.set(new StringBuilder());
                        if (!fullText.isBlank()) {
                            log.info("[Voice-SDK] Agent 回答完成，开始合成语音，长度：{}", fullText.length());
                            return Flux.concat(Flux.just(event), sdkSpeechService.synthesize(fullText));
                        }
                    }
                    if (event.text() != null) {
                        agentBuffer.get().append(event.text());
                    }
                    return Flux.just(event);
                });
    }
}
