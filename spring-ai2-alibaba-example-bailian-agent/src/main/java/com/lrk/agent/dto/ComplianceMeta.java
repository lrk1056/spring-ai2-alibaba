package com.lrk.agent.dto;

/**
 * 课程14 页面展示的应用元数据，不包含 API Key。
 *
 * @param appName  百炼应用名称
 * @param appId    百炼应用 ID
 * @param endpoint 流式审核接口地址
 * @param maxChars 单次提交的文本字符上限
 */
public record ComplianceMeta(String appName, String appId, String endpoint, int maxChars) {
}
