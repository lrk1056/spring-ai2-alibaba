package com.lrk.agent.voice.service;

import cn.hutool.core.util.StrUtil;
import com.alibaba.dashscope.utils.Constants;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import com.alibaba.dashscope.audio.asr.recognition.Recognition;
import com.alibaba.dashscope.audio.asr.recognition.RecognitionParam;
import com.alibaba.dashscope.audio.tts.SpeechSynthesisAudioFormat;
import com.alibaba.dashscope.audio.tts.SpeechSynthesisParam;
import com.alibaba.dashscope.audio.tts.SpeechSynthesisResult;
import com.alibaba.dashscope.audio.tts.SpeechSynthesizer;
import com.alibaba.dashscope.common.ResultCallback;
import com.lrk.agent.voice.event.TTSChunkEvent;
import com.lrk.agent.voice.event.VoiceAgentEvent;
import io.reactivex.BackpressureStrategy;
import io.reactivex.Flowable;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

/**
 * 课程31：直接调用 DashScope 实时语音 SDK（dashscope-sdk-java）。
 * <p>
 * - TTS：SpeechSynthesizer.call(param, ResultCallback) 流式回调音频帧（cosyvoice-v3-flash）；
 * - STT：Recognition.streamCall(param, 音频 Flowable) 一次性识别 PCM 16k 音频（fun-asr-realtime）。
 * 未配置 AI_DASHSCOPE_API_KEY 时返回明确错误事件，由上层提示用户。
 */
@Service
@Slf4j
public class DashScopeSdkSpeechService {

    @Value("${spring.ai.dashscope.api-key:}")
    private String apiKey;

    @Value("${voice.stt.model:fun-asr-realtime}")
    private String sttModelName;

    @Value("${voice.sdk.tts-model:cosyvoice-v3-flash}")
    private String ttsModelName;

    @Value("${voice.sdk.tts-voice:longanyang}")
    private String ttsVoiceName;

    @Value("${voice.sdk.websocket-url:}")
    private String websocketUrl;

    /**
     * 可选：配置业务空间专属 WebSocket 地址（新模型推荐使用）。
     */
    @PostConstruct
    public void initWebsocketUrl() {
        if (StrUtil.isNotBlank(websocketUrl)) {
            Constants.baseWebsocketApiUrl = websocketUrl;
            log.info("[Voice-SDK] 使用自定义 WebSocket 地址：{}", websocketUrl);
        }
    }

    /**
     * 使用 DashScope SDK 合成语音（PCM 16k）。
     */
    public Flux<VoiceAgentEvent> synthesize(String text) {
        if (text == null || text.isBlank()) {
            return Flux.empty();
        }
        if (apiKey == null || apiKey.isBlank()) {
            return Flux.error(new IllegalStateException("未配置 AI_DASHSCOPE_API_KEY，无法调用 DashScope 语音合成"));
        }
        log.info("[Voice-SDK] 调用 SpeechSynthesizer 合成语音，文本：{}", text);
        return Flux.create(emitter -> {
            SpeechSynthesizer synthesizer = new SpeechSynthesizer();
            // 创建合成参数
            SpeechSynthesisParam param = SpeechSynthesisParam.builder()
                    .apiKey(apiKey)
                    .model(ttsModelName)
                    .parameter("voice", ttsVoiceName)
                    .format(SpeechSynthesisAudioFormat.PCM)
                    .sampleRate(16000)
                    .text(text)
                    .build();
            AtomicBoolean finished = new AtomicBoolean(false);
            try {
                // 流式回调音频帧
                synthesizer.call(param, new ResultCallback<>() {
                    @Override
                    public void onEvent(SpeechSynthesisResult result) {
                        if (result.getAudioFrame() != null) {
                            byte[] audio = new byte[result.getAudioFrame().remaining()];
                            result.getAudioFrame().get(audio);
                            if (audio.length > 0) {
                                emitter.next(TTSChunkEvent.create(audio));
                            }
                        }
                    }

                    @Override
                    public void onComplete() {
                        if (finished.compareAndSet(false, true)) {
                            log.info("[Voice-SDK] 语音合成完成");
                            emitter.complete();
                        }
                    }

                    @Override
                    public void onError(Exception e) {
                        if (finished.compareAndSet(false, true)) {
                            log.error("[Voice-SDK] 语音合成失败：{}", e.getMessage(), e);
                            emitter.error(e);
                        }
                    }
                });
            } catch (Exception e) {
                log.error("[Voice-SDK] 调用 SpeechSynthesizer 异常：{}", e.getMessage(), e);
                emitter.error(e);
            }
        });
    }

    /**
     * 使用 DashScope SDK 识别 PCM 16k 音频为文本（阻塞调用）。
     */
    public String transcribe(byte[] audioBytes) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("未配置 AI_DASHSCOPE_API_KEY，无法调用 DashScope 语音识别");
        }
        log.info("[Voice-SDK] 调用 Recognition 识别音频，字节数：{}", audioBytes.length);
        try {
            Recognition recognizer = new Recognition();
            // 创建识别参数
            RecognitionParam param = RecognitionParam.builder()
                    .model(sttModelName)
                    .format("pcm")
                    .sampleRate(16000)
                    .apiKey(apiKey)
                    .build();
            // 创建音频流，每次读取 1024 字节
            Flowable<ByteBuffer> audioStream = Flowable.create(emitter -> {
                int chunkSize = 1024;
                try {
                    for (int i = 0; i < audioBytes.length; i += chunkSize) {
                        if (emitter.isCancelled()) {
                            break;
                        }
                        int end = Math.min(i + chunkSize, audioBytes.length);
                        emitter.onNext(ByteBuffer.wrap(audioBytes, i, end - i));
                        Thread.sleep(20);
                    }
                    emitter.onComplete();
                } catch (Exception e) {
                    emitter.onError(e);
                }
            }, BackpressureStrategy.BUFFER);

            StringBuilder result = new StringBuilder();
            // 阻塞调用，一次性识别 PCM 16k 音频
            recognizer.streamCall(param, audioStream).blockingForEach(r -> {
                if (r.isSentenceEnd() && r.getSentence() != null) {
                    result.append(r.getSentence().getText());
                }
            });
            log.info("[Voice-SDK] 语音识别结果：{}", result);
            return result.toString();
        } catch (Exception e) {
            log.error("[Voice-SDK] 语音识别失败：{}", e.getMessage(), e);
            throw new RuntimeException("语音识别失败：" + e.getMessage(), e);
        }
    }
}
