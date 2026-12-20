package com.lrk.controller;

import com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeImageProperties;
import com.lrk.dto.ImageRequest;
import com.lrk.dto.ImageResult;
import com.lrk.dto.MultimodalMeta;
import com.lrk.dto.TranscriptionRequest;
import com.lrk.dto.TranscriptionResult;
import com.lrk.dto.TtsRequest;
import com.lrk.dto.TtsResult;
import com.lrk.service.ImageService;
import com.lrk.service.TranscriptionService;
import com.lrk.service.TtsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 课程15 多模态示例接口：文生图、语音合成、语音识别。
 */
@RestController
@RequestMapping("/multimodal")
public class MultimodalController {

    /** qwen3-tts-flash 常用音色 */
    private static final List<String> VOICES = List.of("Cherry", "Serena", "Ethan", "Chelsie");

    private final ImageService imageService;
    private final TtsService ttsService;
    private final TranscriptionService transcriptionService;
    private final DashScopeImageProperties imageProperties;

    @Value("${spring.ai.dashscope.api-key:}")
    private String apiKey;

    public MultimodalController(ImageService imageService, TtsService ttsService, TranscriptionService transcriptionService, DashScopeImageProperties imageProperties) {
        this.imageService = imageService;
        this.ttsService = ttsService;
        this.transcriptionService = transcriptionService;
        this.imageProperties = imageProperties;
    }

    /**
     * 能力清单：模型名称、音色列表与密钥状态，供前端展示。
     */
    @GetMapping("/meta")
    public MultimodalMeta meta() {
        boolean keyMissing = apiKey == null || apiKey.isBlank();
        return new MultimodalMeta(!keyMissing, keyMissing, imageProperties.getModel(), TtsService.MODEL, TranscriptionService.MODEL, VOICES);
    }

    /**
     * 文生图：根据描述生成图片，返回图片 URL 列表。
     */
    @PostMapping("/image")
    public ImageResult image(@RequestBody ImageRequest request) {
        return imageService.generate(request);
    }

    /**
     * 语音合成：文本转语音，返回可播放的音频 URL。
     */
    @PostMapping("/tts")
    public TtsResult tts(@RequestBody TtsRequest request) {
        return ttsService.synthesize(request);
    }

    /**
     * 语音识别：识别公网音频文件，返回文本。
     */
    @PostMapping("/transcription")
    public TranscriptionResult transcription(@RequestBody TranscriptionRequest request) {
        return transcriptionService.transcribe(request);
    }
}
