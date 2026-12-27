package com.lrk.agent.voice.service;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.lrk.agent.voice.event.AgentChunkEvent;
import com.lrk.agent.voice.event.AgentEndEvent;
import com.lrk.agent.voice.event.VoiceAgentEvent;
import java.util.List;
import java.util.Optional;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * 把 ReactAgent 包装成响应式事件流：调用完成后依次发出 agent_chunk 与 agent_end 事件。
 */
@Service
@Slf4j
public class VoiceAgentService {

    private final ReactAgent voiceAgent;

    public VoiceAgentService(ReactAgent voiceAgent) {
        this.voiceAgent = voiceAgent;
    }

    /**
     * 调用语音助手 Agent，返回文本事件流。
     */
    public Flux<VoiceAgentEvent> chat(String threadId, String userMessage) {
        log.info("[Voice] Agent 对话，threadId={}，用户：{}", threadId, userMessage);
        return Mono.fromCallable(() -> {
                    RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
                    NodeOutput output = voiceAgent.invokeAndGetOutput(userMessage, config).orElse(null);
                    return extractResponse(output);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(response -> {
                    log.info("[Voice] Agent 回复：{}", response);
                    return Flux.just(AgentChunkEvent.create(response), (VoiceAgentEvent) AgentEndEvent.create());
                });
    }

    /**
     * 同步调用（REST 接口使用）。
     */
    public String chatSync(String threadId, String userMessage) {
        try {
            RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
            NodeOutput output = voiceAgent.invokeAndGetOutput(userMessage, config).orElse(null);
            return extractResponse(output);
        } catch (Exception e) {
            log.error("[Voice] 同步调用 Agent 失败：{}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    private String extractResponse(NodeOutput output) {
        if (output == null) {
            return "没有生成任何回答";
        }
        if (output.state().value("output").isPresent()) {
            return String.valueOf(output.state().value("output").get());
        }
        Optional<List<Message>> messages = output.state().value("messages");
        if (messages.isPresent() && !messages.get().isEmpty()) {
            List<Message> list = messages.get();
            return list.get(list.size() - 1).getText();
        }
        return output.state().toString();
    }
}
