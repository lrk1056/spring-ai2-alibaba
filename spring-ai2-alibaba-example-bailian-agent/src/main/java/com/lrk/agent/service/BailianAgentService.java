package com.lrk.agent.service;

import com.alibaba.cloud.ai.dashscope.agent.DashScopeAgent;
import com.alibaba.cloud.ai.dashscope.agent.DashScopeAgentOptions;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.Objects;
import java.util.UUID;

/**
 * 通过百炼应用 ID 调用内容合规审核应用。
 * 审核规则、模型和输出格式都维护在百炼应用中，这里只负责传递文本并读取增量结果。
 */
@Service
public class BailianAgentService {

    private final DashScopeAgent agent;

    private final String appId;

    public BailianAgentService(DashScopeAgent agent, @Value("${spring.ai.dashscope.agent.app-id}") String appId) {
        this.agent = agent;
        this.appId = appId;
    }

    public String appId() {
        return this.appId;
    }

    public String sessionId(String requested) {
        return StringUtils.hasText(requested) ? requested : "review-" + UUID.randomUUID();
    }

    /**
     * 流式审核
     *
     * @param text 待审文本
     * @param sessionId 会话 ID
     */
    public Flux<String> stream(String text, String sessionId) {
        DashScopeAgentOptions options = DashScopeAgentOptions.builder()
                .appId(this.appId)
                .sessionId(sessionId)
                .incrementalOutput(true)    // 增量输出，每次返回部分结果
                .hasThoughts(false)         // 不返回应用思考过程
                .build();

        return this.agent.stream(new Prompt(text, options))
                .map(ChatResponse::getResult)
                .filter(Objects::nonNull)
                .map(generation -> generation.getOutput().getText())
                .filter(StringUtils::hasLength);
    }

    /**
     * 参考示例的原样写法：只传 appId，直接返回应用文本流。
     */
    public Flux<String> streamRaw(String message) {
        return this.agent.stream(new Prompt(message, DashScopeAgentOptions.builder().appId(this.appId).build()))
                .map(ChatResponse::getResult)
                .filter(Objects::nonNull)
                .map(generation -> generation.getOutput().getText());
    }
}
