package com.lrk.agent.graph.model;

/**
 * 图结构文本：type 为 MERMAID / PLANTUML，content 为对应的图定义文本。
 */
public record GraphView(String name, String type, String content) {
}
