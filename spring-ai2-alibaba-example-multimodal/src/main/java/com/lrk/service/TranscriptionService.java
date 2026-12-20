package com.lrk.service;

import com.lrk.dto.TranscriptionRequest;
import com.lrk.dto.TranscriptionResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 语音识别服务：qwen3-asr-flash 识别公网音频文件，返回文本。
 * <p>
 * 说明：spring-ai-alibaba 2.1.0.1 的 DashScope 转写响应类在 Jackson 反序列化时
 * 会触发 "AudioTranscription must not be null" 断言异常，因此这里直接调用
 * DashScope OpenAI 兼容模式端点（与框架 QWEN_ASR 常量同地址），自行解析结果。
 */
@Service
public class TranscriptionService {

    /** 使用的语音识别模型 */
    public static final String MODEL = "qwen3-asr-flash";

    /** DashScope OpenAI 兼容模式地址（与框架 DashScopeAudioApiConstants.QWEN_ASR 一致） */
    private static final String DASHSCOPE_BASE_URL = "https://dashscope.aliyuncs.com";

    private final RestClient restClient;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public TranscriptionService(@Value("${spring.ai.dashscope.api-key}") String apiKey) {
        this.restClient = RestClient.builder()
                .baseUrl(DASHSCOPE_BASE_URL)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * 识别音频文件内容。
     *
     * @param request 音频 URL 与可选格式
     * @return 识别文本
     */
    public TranscriptionResult transcribe(TranscriptionRequest request) {
        long start = System.currentTimeMillis();

        Map<String, Object> inputAudio = new HashMap<>();
        inputAudio.put("data", request.getAudioUrl());
        if (request.getFormat() != null && !request.getFormat().isBlank()) {
            inputAudio.put("format", request.getFormat());
        }

        Map<String, Object> body = Map.of(
                "model", MODEL,
                "messages", List.of(Map.of(
                        "role", "user",
                        "content", List.of(Map.of(
                                "type", "input_audio",
                                "input_audio", inputAudio)))),
                "stream", false);

        String responseBody;
        try {
            responseBody = restClient.post()
                    .uri("/compatible-mode/v1/chat/completions")
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("语音识别调用失败：" + errorMessage(e), e);
        }

        String text = jsonMapper.readTree(responseBody == null ? "" : responseBody)
                .path("choices")
                .path(0)
                .path("message")
                .path("content")
                .asString("");

        return new TranscriptionResult(MODEL, text, System.currentTimeMillis() - start);
    }

    /**
     * 从 DashScope 错误响应中提取提示信息。
     */
    private String errorMessage(RestClientResponseException e) {
        try {
            return jsonMapper.readTree(e.getResponseBodyAsString())
                    .path("error")
                    .path("message")
                    .asString(e.getMessage());
        } catch (Exception ignored) {
            return e.getMessage();
        }
    }
}
