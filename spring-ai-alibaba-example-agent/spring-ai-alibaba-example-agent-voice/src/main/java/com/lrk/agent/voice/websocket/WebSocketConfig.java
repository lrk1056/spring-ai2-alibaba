package com.lrk.agent.voice.websocket;

import com.lrk.agent.voice.service.VoiceFrameworkPipeline;
import com.lrk.agent.voice.service.VoiceSdkPipeline;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

/**
 * WebSocket 配置：注册课程31 的框架事件流版与 DashScope SDK 版两个语音端点。
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final VoiceFrameworkPipeline frameworkPipeline;
    private final VoiceSdkPipeline sdkPipeline;

    public WebSocketConfig(VoiceFrameworkPipeline frameworkPipeline, VoiceSdkPipeline sdkPipeline) {
        this.frameworkPipeline = frameworkPipeline;
        this.sdkPipeline = sdkPipeline;
    }

    /**
     * 注册 WebSocket 处理器：
     * - /ws/voice/framework：框架事件流版；
     * - /ws/voice/sdk：DashScope SDK 版。
     * @param registry
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new VoiceWebSocketHandler("framework", frameworkPipeline, sdkPipeline), "/ws/voice/framework").setAllowedOrigins("*");
        registry.addHandler(new VoiceWebSocketHandler("sdk", frameworkPipeline, sdkPipeline), "/ws/voice/sdk").setAllowedOrigins("*");
    }

    /**
     * 放大 WebSocket 文本/二进制缓冲区，便于传输 PCM 音频片段。
     */
    @Bean
    public ServletServerContainerFactoryBean createWebSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(1024 * 1024);
        container.setMaxBinaryMessageBufferSize(1024 * 1024);
        return container;
    }
}
