package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程15：多模态示例。
 * <p>
 * 融合官方 dashscope-image 与 dashscope-audio 两个示例：
 * 图像生成（ImageModel）、语音合成（TextToSpeechModel）、语音识别（TranscriptionModel）
 * 共用一个 DashScope API Key，在同一个工程内演示。
 */
@SpringBootApplication
public class MultimodalApplication {

    public static void main(String[] args) {
        SpringApplication.run(MultimodalApplication.class, args);
    }
}
