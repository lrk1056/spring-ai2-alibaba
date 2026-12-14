package com.lrk.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

/**
 * 自定义 Advisor：同时支持同步与流式，记录请求耗时与文本长度。
 *
 * 执行顺序由 getOrder() 决定：值越小越先进入（请求阶段），返回时越晚退出（响应阶段），整体呈"栈"结构。
 */
@Slf4j
public class MyTimingAdvisor implements CallAdvisor, StreamAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        long start = System.currentTimeMillis();
        log.info("[MyTimingAdvisor] 同步请求进入，用户输入={}", request.prompt().getUserMessage());
        ChatClientResponse response = chain.nextCall(request);
        log.info("[MyTimingAdvisor] 同步响应返回，耗时={}ms", System.currentTimeMillis() - start);
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        long start = System.currentTimeMillis();
        log.info("[MyTimingAdvisor] 流式请求进入");
        return chain.nextStream(request)
                .doOnComplete(() -> log.info("[MyTimingAdvisor] 流式响应完成，耗时={}ms", System.currentTimeMillis() - start));
    }

    @Override
    public String getName() {
        return "my-timing-advisor";
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }
}
