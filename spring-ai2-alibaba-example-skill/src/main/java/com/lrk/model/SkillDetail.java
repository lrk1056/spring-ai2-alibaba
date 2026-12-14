package com.lrk.model;

/**
 * 技能详情：在清单字段之外追加 SKILL.md 全文，对应模型调用 read_skill 之后才拿到的内容。
 */
public record SkillDetail(String name, String description, String path, int contentLength, String content) {
}
