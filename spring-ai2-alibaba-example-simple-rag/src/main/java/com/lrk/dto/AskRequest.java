package com.lrk.dto;

/**
 * RAG 问答请求。
 *
 * @param question  用户问题
 * @param topK      检索片段数，默认 4
 * @param threshold 相似度阈值，默认 0.35
 */
public record AskRequest(String question, Integer topK, Double threshold) {
}
