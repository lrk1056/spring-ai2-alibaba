package com.lrk.agent.auditor.controller;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.agent.flow.agent.SequentialAgent;
import com.lrk.agent.auditor.support.AgentSupport;
import java.util.Optional;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程28：LLM Auditor 接口。
 * <p>
 * POST /auditor/chat 输入问题与待审答案（答案可留空），返回核查发现与修订后的答案。
 */
@RestController
@RequestMapping("/auditor")
@Slf4j
public class AuditorController {

    private final SequentialAgent auditorAgent;

    public AuditorController(SequentialAgent auditorAgent) {
        this.auditorAgent = auditorAgent;
    }

    @PostMapping("/chat")
    public AuditorResponse chat(@RequestBody AuditorRequest request) {
        if (request.question() == null || request.question().isBlank()) {
            return new AuditorResponse(null, null, null, false, "问题不能为空");
        }
        String input = buildInput(request.question(), request.answer());
        log.info("[Auditor] 收到审校请求，问题：{}，是否带原始答案：{}", request.question(), request.answer() != null);
        try {
            Optional<OverAllState> result = auditorAgent.invoke(input);
            if (result.isEmpty()) {
                return new AuditorResponse(null, null, null, false, "审校没有返回结果");
            }
            // 获取状态
            OverAllState state = result.get();

            // 审查结果
            String critic = state.value("critic_agent_output", AssistantMessage.class).map(AssistantMessage::getText).orElse(null);
            // 修订结果
            String revised = state.value("reviser_agent_output", AssistantMessage.class).map(AssistantMessage::getText).orElse(null);
            if (AgentSupport.isApiKeyError(critic) || AgentSupport.isApiKeyError(revised)) {
                return new AuditorResponse(request.answer(), critic, revised, false, AgentSupport.API_KEY_HINT);
            }
            log.info("[Auditor] 审校完成，critic 长度：{}，revised 长度：{}", critic == null ? 0 : critic.length(), revised == null ? 0 : revised.length());
            return new AuditorResponse(request.answer(), critic, revised, true, null);
        } catch (Exception e) {
            log.error("[Auditor] 审校失败：{}", e.getMessage(), e);
            return new AuditorResponse(request.answer(), null, null, false, AgentSupport.friendlyMessage(e));
        }
    }

    private String buildInput(String question, String answer) {
        if (answer == null || answer.isBlank()) {
            return "问题：" + question + "\n待审校答案：（未提供，请先给出你的答案，再进行核查与修订）";
        }
        return "问题：" + question + "\n待审校答案：" + answer;
    }

    public record AuditorRequest(String question, String answer) {
    }

    public record AuditorResponse(String originalAnswer, String critic, String revised, boolean success, String error) {
    }
}
