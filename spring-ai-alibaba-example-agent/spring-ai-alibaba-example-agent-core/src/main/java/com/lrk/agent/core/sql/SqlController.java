package com.lrk.agent.core.sql;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.lrk.agent.core.support.ChatRequest;
import com.lrk.agent.core.support.ChatResponse;
import com.lrk.agent.core.support.AgentSupport;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程25：SQL Agent 对话接口。
 */
@RestController
@RequestMapping("/sql")
@Slf4j
public class SqlController {

    private final ReactAgent sqlAgent;

    public SqlController(@Qualifier("sqlAgent") ReactAgent sqlAgent) {
        this.sqlAgent = sqlAgent;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        String threadId = request.threadId() == null || request.threadId().isBlank() ? UUID.randomUUID().toString() : request.threadId();
        log.info("[SQL] 收到查询问题，threadId={}，问题：{}", threadId, request.message());
        try {
            // 设置线程 ID，用于日志输出
            RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
            // 调用 SQL Agent 获取节点输出
            NodeOutput output = sqlAgent.invokeAndGetOutput(request.message(), config).orElse(null);

            String answer = AgentSupport.extractText(output);
            if (AgentSupport.isApiKeyError(answer)) {
                log.warn("[API-Key] 模型鉴权失败，返回友好提示");
                return new ChatResponse(AgentSupport.API_KEY_HINT, threadId, false);
            }
            log.info("[SQL] 回答完成，threadId={}，结果：{}", threadId, answer);
            return new ChatResponse(answer, threadId, true);
        } catch (Exception e) {
            log.error("[SQL] 查询处理失败：{}", e.getMessage(), e);
            return new ChatResponse("处理失败：" + AgentSupport.friendlyMessage(e), threadId, false);
        }
    }

}
