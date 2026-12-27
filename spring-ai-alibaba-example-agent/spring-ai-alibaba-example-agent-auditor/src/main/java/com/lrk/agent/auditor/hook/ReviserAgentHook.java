package com.lrk.agent.auditor.hook;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.hook.ModelHook;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.springframework.ai.chat.messages.AssistantMessage;

/**
 * Reviser Agent 钩子：模型输出后清除原示例约定中的结束标记 ---END-OF-EDIT---。
 */
@Slf4j
public class ReviserAgentHook extends ModelHook {

    private static final String END_MARKER = "---END-OF-EDIT---";

    @Override
    public String getName() {
        return "ReviserAgentHook";
    }

    @Override
    public CompletableFuture<Map<String, Object>> beforeModel(OverAllState state, RunnableConfig config) {
        return CompletableFuture.completedFuture(Map.of());
    }

    @Override
    public CompletableFuture<Map<String, Object>> afterModel(OverAllState state, RunnableConfig config) {
        Object value = state.value("reviser_agent_output").orElse(null);
        if (!(value instanceof AssistantMessage message)) {
            return CompletableFuture.completedFuture(Map.of());
        }

        String text = message.getText();
        if (text == null || !text.contains(END_MARKER)) {
            return CompletableFuture.completedFuture(Map.of());
        }

        String cleaned = text.replace(END_MARKER, "").trim();
        log.info("[Auditor] 已清除修订答案中的结束标记 ---END-OF-EDIT---");
        AssistantMessage newMessage = AssistantMessage.builder().content(cleaned).build();
        Map<String, Object> updates = new HashMap<>();
        updates.put("reviser_agent_output", newMessage);
        return CompletableFuture.completedFuture(updates);
    }
}
