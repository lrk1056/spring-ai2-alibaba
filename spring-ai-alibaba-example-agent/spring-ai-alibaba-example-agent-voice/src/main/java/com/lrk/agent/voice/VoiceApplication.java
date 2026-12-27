package com.lrk.agent.voice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程31 启动类：语音助手示例。
 * <p>
 * 同一进程内提供两套实现：
 * 1）框架事件流版：/voice/framework/**、/ws/voice/framework（Spring AI 的 TranscriptionModel / TextToSpeechModel + ReactAgent）；
 * 2）DashScope SDK 版：/voice/sdk/**、/ws/voice/sdk（直接调用 dashscope-sdk-java 的 Recognition / SpeechSynthesizer）。
 */
@SpringBootApplication
public class VoiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(VoiceApplication.class, args);
    }
}
