package com.lrk.dto;

import java.util.List;

/**
 * RAG 问答结果。
 *
 * @param question   用户问题
 * @param answer     模型答案
 * @param references QuestionAnswerAdvisor 本次实际命中的片段
 * @param latencyMs  检索 + 生成耗时
 */
public record RagAnswer(String question, String answer, List<DocumentChunkView> references, long latencyMs) {
}
