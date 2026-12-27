package com.lrk.agent.auditor.hook;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.hook.ModelHook;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.springframework.ai.chat.messages.AssistantMessage;

/**
 * Critic Agent 钩子：模型输出后记录审校结果日志。
 * <p>
 * 原示例在此时把工具返回的引用附加到答案末尾；这里保留最小实现，只做中文日志观察。
 */
@Slf4j
public class CriticAgentHook extends ModelHook {

    @Override
    public String getName() {
        return "CriticAgentHook";
    }

    @Override
    public CompletableFuture<Map<String, Object>> beforeModel(OverAllState state, RunnableConfig config) {
        return CompletableFuture.completedFuture(Map.of());
    }

    @Override
    public CompletableFuture<Map<String, Object>> afterModel(OverAllState state, RunnableConfig config) {
        state.value("critic_agent_output").ifPresent(value -> {
            if (value instanceof AssistantMessage message) {
                log.info("[Auditor] critic_agent 审校完成，输出长度：{}", message.getText().length());
            }
        });
        return CompletableFuture.completedFuture(Map.of());
    }
}
