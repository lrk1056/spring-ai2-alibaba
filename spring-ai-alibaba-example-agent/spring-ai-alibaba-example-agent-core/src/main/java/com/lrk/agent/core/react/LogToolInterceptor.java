package com.lrk.agent.core.react;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;

/**
 * 工具调用日志拦截器：在每次工具调用前后打印中文日志，便于观察 ReAct 循环。
 */
@Slf4j
public class LogToolInterceptor extends ToolInterceptor {

    @Override
    public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
        long start = System.currentTimeMillis();
        log.info("[ReAct] 调用工具：{}，参数：{}", request.getToolName(), request.getArguments());
        try {
            ToolCallResponse response = handler.call(request);
            log.info("[ReAct] 工具 {} 执行完成，耗时 {} ms，结果：{}", request.getToolName(), System.currentTimeMillis() - start, response);
            return response;
        } catch (Exception e) {
            log.error("[ReAct] 工具 {} 执行失败：{}", request.getToolName(), e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public String getName() {
        return "LogToolInterceptor";
    }
}
