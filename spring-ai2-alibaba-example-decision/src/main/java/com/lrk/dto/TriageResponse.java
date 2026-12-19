package com.lrk.dto;

import java.util.List;
import java.util.Map;

/**
 * 一次决策调用同时返回三类答案。
 *
 * @param ticketId 工单编号
 * @param model    实际调用的模型
 * @param department 选择题：负责部门
 * @param escalate   是非题：是否升级人工
 * @param severity   评分题：严重程度
 * @param latencyMs  本地观测到的调用耗时
 */
public record TriageResponse(
        String ticketId,
        String model,
        ChoiceResult department,
        YesNoResult escalate,
        ScoreResult severity,
        long latencyMs) {

    /**
     * 选择题答案。
     *
     * @param value         命中的选项 key
     * @param label         选项中文名
     * @param confidence    置信度
     * @param probabilities 各选项概率
     * @param rankedOptions 按概率从高到低排序的选项
     */
    public record ChoiceResult(
            String value,
            String label,
            double confidence,
            Map<String, Double> probabilities,
            List<String> rankedOptions) {
    }

    /**
     * 是非题答案。
     *
     * @param yes       是否回答“是”
     * @param probability 回答“是”的概率
     */
    public record YesNoResult(boolean yes, double probability) {
    }

    /**
     * 评分题答案。
     *
     * @param score         模型给出的连续分数
     * @param nearestLevel  最接近的离散等级
     * @param label         等级中文名
     * @param confidence    置信度
     * @param probabilities 各等级概率
     */
    public record ScoreResult(
            double score,
            int nearestLevel,
            String label,
            double confidence,
            List<Double> probabilities) {
    }
}
