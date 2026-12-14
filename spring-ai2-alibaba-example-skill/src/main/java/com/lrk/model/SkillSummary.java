package com.lrk.model;

import com.alibaba.cloud.ai.graph.skills.SkillMetadata;

/**
 * 技能清单项：只包含“渐进式披露”第一层对外暴露的字段，正文不在其中。
 */
public record SkillSummary(String name, String description, String path, String source) {

    public static SkillSummary of(SkillMetadata metadata) {
        return new SkillSummary(metadata.getName(), metadata.getDescription(), metadata.getSkillPath(), metadata.getSource());
    }
}
