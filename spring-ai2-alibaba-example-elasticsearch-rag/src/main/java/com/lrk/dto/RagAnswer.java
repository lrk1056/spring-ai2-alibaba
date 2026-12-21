package com.lrk.dto;

import java.util.List;

/**
 * RAG 同步问答结果：答案 + 本次实际命中的参考资料。
 */
public record RagAnswer(String answer, List<DocumentView> references) {
}
