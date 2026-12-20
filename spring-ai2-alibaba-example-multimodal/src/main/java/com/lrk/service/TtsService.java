package com.lrk.service;

import com.alibaba.cloud.ai.dashscope.audio.tts.DashScopeAudioSpeechOptions;
import com.alibaba.cloud.ai.dashscope.audio.tts.DashScopeTTSApiSpec;
import com.alibaba.cloud.ai.dashscope.spec.DashScopeModel;
import com.lrk.dto.TtsRequest;
import com.lrk.dto.TtsResult;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.audio.tts.TextToSpeechResponse;
import org.springframework.ai.audio.tts.TextToSpeechModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 语音合成服务：qwen3-tts-flash 同步调用，直接返回音频 URL，前端可直接播放。
 */
@Service
public class TtsService {

    /** 使用的语音合成模型 */
    public static final String MODEL = DashScopeModel.AudioModel.QWEN3_TTS_FLASH.getValue();

    /** 默认音色 */
    private static final String DEFAULT_VOICE = "Cherry";

    private final TextToSpeechModel speechModel;

    public TtsService(@Qualifier("dashScopeSpeechSynthesisModel") TextToSpeechModel speechModel) {
        this.speechModel = speechModel;
    }

    /**
     * 把文本合成为语音。
     *
     * @param request 文本、音色与语速
     * @return 音频 URL
     */
    public TtsResult synthesize(TtsRequest request) {
        long start = System.currentTimeMillis();
        String voice = request.getVoice() == null || request.getVoice().isBlank() ? DEFAULT_VOICE : request.getVoice();

        DashScopeAudioSpeechOptions options = DashScopeAudioSpeechOptions.builder()
                .model(MODEL)
                .voice(voice)
                // qwen3-tts 系列使用 speed 控制语速（cosyvoice 系列为 rate）
                .speed(request.getRate() == null ? null : request.getRate().doubleValue())
                .build();

        TextToSpeechResponse response = speechModel.call(new TextToSpeechPrompt(request.getText(), options));
        DashScopeTTSApiSpec.DashScopeAudioTTSResponse ttsResponse = (DashScopeTTSApiSpec.DashScopeAudioTTSResponse) response;
        String audioUrl = ttsResponse.getOutput().audio().url();
        return new TtsResult(MODEL, audioUrl, voice, System.currentTimeMillis() - start);
    }
}
