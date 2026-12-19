package com.lrk.controller;

import com.lrk.config.DecisionProperties;
import com.lrk.dto.DecisionRequest;
import com.lrk.dto.SampleTicket;
import com.lrk.dto.TriageResponse;
import com.lrk.service.DecisionService;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * DecisionModel 抉择模型课程接口。
 */
@RestController
@RequestMapping("/decision")
@RequiredArgsConstructor
public class DecisionController {

    private final DecisionService decisionService;
    private final DecisionProperties properties;

    /**
     * 查看当前模型和配置状态，不触发真实模型调用。
     */
    @GetMapping("/meta")
    public Map<String, Object> meta() {
        return Map.of(
                "model", properties.getModel(),
                "ready", isReady(),
                "questionTypes", List.of("choice", "noul", "score"));
    }

    /**
     * 返回一条可直接用于演示的工单。
     */
    @GetMapping("/sample")
    public SampleTicket sample() {
        return new SampleTicket("T-2026-001", "用户反馈：今天 10:20 开始，企业版控制台登录后一直提示 502，刷新和换浏览器都不行。我们下午要给客户演示，麻烦尽快处理。");
    }

    /**
     * 工单分诊：一次调用返回部门、是否升级和严重程度三类答案。
     *
     * @param request 工单编号与正文
     * @return 结构化决策结果
     */
    @PostMapping("/triage")
    public TriageResponse triage(@RequestBody DecisionRequest request) {
        return decisionService.triage(request);
    }

    private boolean isReady() {
        return StringUtils.hasText(properties.getApiKey()) && StringUtils.hasText(properties.getBaseUrl()) && !properties.getBaseUrl().contains("YOUR_WORKSPACE_ID");
    }
}
