package com.lrk.service;

import com.lrk.config.DecisionProperties;
import com.lrk.dto.DecisionRequest;
import com.lrk.dto.TriageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.ChoiceAnswer;
import org.springframework.ai.decision.answer.ScoreAnswer;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.question.ChoiceQuestion;
import org.springframework.ai.decision.question.ScoreQuestion;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 工单分诊：一次 DecisionModel 调用同时完成部门选择、升级判断和严重程度评分。
 */
@Service
@RequiredArgsConstructor
public class DecisionService {

    private static final Map<String, String> DEPARTMENT_LABELS = Map.of(
            "technical", "技术支持",
            "billing", "计费与订单",
            "account", "账号与权限",
            "other", "其他");

    private static final Map<Integer, String> SEVERITY_LABELS = Map.of(
            0, "咨询",
            1, "轻微",
            2, "部分受阻",
            3, "核心不可用",
            4, "资损或安全");

    private final DecisionModel decisionModel;
    private final DecisionProperties properties;

    /**
     * 对工单执行一次结构化决策。
     */
    public TriageResponse triage(DecisionRequest request) {
        if (request == null || !StringUtils.hasText(request.content())) {
            throw new IllegalArgumentException("工单内容不能为空");
        }

        String content = request.content().trim();
        String ticketId = StringUtils.hasText(request.ticketId()) ? request.ticketId().trim() : "T-" + UUID.randomUUID().toString().substring(0, 8);

        long started = System.nanoTime();
        DecisionResponse response = decisionModel.call(buildPrompt(content));
        long latencyMs = Math.round((System.nanoTime() - started) / 1_000_000.0);

        ChoiceAnswer department = response.getChoice("department");
        YesNoAnswer escalate = response.getYesNo("escalate");
        ScoreAnswer severity = response.getScore("severity");
        if (department == null || escalate == null || severity == null) {
            throw new IllegalStateException("决策模型未返回完整答案，请检查模型输出或稍后重试");
        }

        String model = response.getMetadata() != null && response.getMetadata().getModel() != null ? response.getMetadata().getModel() : properties.getModel();

        TriageResponse.ChoiceResult departmentResult = new TriageResponse.ChoiceResult(
                department.getValue(),
                DEPARTMENT_LABELS.getOrDefault(department.getValue(), department.getValue()),
                valueOrZero(department.getConfidence()),
                department.getProbabilities() == null ? Map.of() : department.getProbabilities(),
                department.getRankedOptions() == null ? List.of() : department.getRankedOptions());

        TriageResponse.YesNoResult escalateResult = new TriageResponse.YesNoResult(escalate.isYes(), escalate.getProbability());

        int nearestLevel = severity.getNearestLevel();
        TriageResponse.ScoreResult severityResult = new TriageResponse.ScoreResult(
                severity.getValue(),
                nearestLevel,
                SEVERITY_LABELS.getOrDefault(nearestLevel, "等级 " + nearestLevel),
                valueOrZero(severity.getConfidence()),
                severity.getProbabilities() == null ? List.of() : severity.getProbabilities());

        return new TriageResponse(ticketId, model, departmentResult, escalateResult, severityResult, latencyMs);
    }

    private DecisionPrompt buildPrompt(String content) {
        String text = """
                你是企业工单分诊助手。请阅读工单内容，完成下面的选择题、是非题和评分题。只做判断，不要输出解释、Markdown 或额外文本。
                
                工单内容：
                %s
                """.formatted(content);

        return DecisionPrompt.builder()
                .text(text)
                .question("department", ChoiceQuestion.builder()
                        .text("这张工单应由哪个部门优先处理？")
                        .option("technical", "技术支持：登录、接口、部署、性能、故障")
                        .option("billing", "计费与订单：支付、退款、发票、套餐")
                        .option("account", "账号与权限：注册、认证、角色、封禁")
                        .option("other", "其他：无法归入以上类别")
                        .build())
                .question("escalate", YesNoQuestion.builder()
                        .text("是否需要立即升级给人工值班？")
                        .whenYes("涉及资损、安全、核心功能全面不可用，或用户明确要求人工")
                        .whenNo("普通咨询、局部问题，可由一线或自助解决")
                        .build())
                .question("severity", ScoreQuestion.builder()
                        .text("请评估问题的严重程度：0 最轻，4 最重。")
                        .level("咨询", "一般咨询，不影响业务")
                        .level("轻微", "局部异常，有替代方案")
                        .level("部分受阻", "部分功能不可用")
                        .level("核心不可用", "核心流程中断")
                        .level("资损或安全", "涉及资金损失、数据泄露或安全风险")
                        .build())
                .build();
    }

    private static double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }
}
