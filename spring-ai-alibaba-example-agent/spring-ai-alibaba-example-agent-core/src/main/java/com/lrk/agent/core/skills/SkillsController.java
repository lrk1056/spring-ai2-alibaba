package com.lrk.agent.core.skills;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.skills.SkillMetadata;
import com.alibaba.cloud.ai.graph.skills.registry.SkillRegistry;
import com.lrk.agent.core.support.ChatRequest;
import com.lrk.agent.core.support.ChatResponse;
import com.lrk.agent.core.support.AgentSupport;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程26：Skills Agent 的对话与技能清单接口。
 */
@RestController
@RequestMapping("/skills")
@Slf4j
public class SkillsController {

    private final ReactAgent skillsAgent;
    private final SkillRegistry skillRegistry;

    public SkillsController(@Qualifier("skillsAgent") ReactAgent skillsAgent, SkillRegistry skillRegistry) {
        this.skillsAgent = skillsAgent;
        this.skillRegistry = skillRegistry;
    }

    /**
     * 列出当前加载的技能，供前端展示。
     */
    @GetMapping("/list")
    public List<SkillItem> list() {
        List<SkillItem> items = skillRegistry.listAll().stream()
                .map(meta -> new SkillItem(meta.getName(), meta.getDescription()))
                .toList();
        log.info("[Skills] 当前可用技能数量：{}", items.size());
        return items;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        String threadId = request.threadId() == null || request.threadId().isBlank() ? UUID.randomUUID().toString() : request.threadId();
        log.info("[Skills] 收到对话请求，threadId={}，问题：{}", threadId, request.message());
        try {
            // 设置线程 ID，用于日志输出
            RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
            // 同步调用 Skills Agent 获取节点输出
            NodeOutput output = skillsAgent.invokeAndGetOutput(request.message(), config).orElse(null);
            // 从输出中提取文本
            String answer = AgentSupport.extractText(output);
            if (AgentSupport.isApiKeyError(answer)) {
                log.warn("[API-Key] 模型鉴权失败，返回友好提示");
                return new ChatResponse(AgentSupport.API_KEY_HINT, threadId, false);
            }
            log.info("[Skills] 回答完成，threadId={}，长度：{}", threadId, answer.length());
            return new ChatResponse(answer, threadId, true);
        } catch (Exception e) {
            log.error("[Skills] 对话处理失败：{}", e.getMessage(), e);
            return new ChatResponse("处理失败：" + AgentSupport.friendlyMessage(e), threadId, false);
        }
    }

    public record SkillItem(String name, String description) {
    }

}
