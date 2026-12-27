package com.lrk.agent.core.rag;

import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.stereotype.Component;

/**
 * 知识检索工具：对内存向量库做相似度检索，返回带来源文件名的片段。
 */
@Component
@Slf4j
public class KnowledgeRetrievalTool {

    private final SimpleVectorStore vectorStore;

    public KnowledgeRetrievalTool(SimpleVectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Tool(name = "retrieve_knowledge", description = "从本地 Spring AI Alibaba 知识库中检索相关片段。参数是查询语句和返回片段数量")
    public String retrieveKnowledge(@ToolParam(description = "检索查询语句") String query,
                                    @ToolParam(description = "返回片段数量，默认 3", required = false) Integer topK) {

        int size = topK == null || topK <= 0 ? 3 : topK;
        log.info("[RAG] 检索知识库，query={}，topK={}", query, size);
        try {
            List<Document> results = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(size).build());
            if (results == null || results.isEmpty()) {
                return "知识库中没有找到相关内容（可能尚未加载或未配置 Embedding 模型）。";
            }
            String text = results.stream()
                    .map(doc -> "【来源：" + doc.getMetadata().getOrDefault("source", "未知") + "】\n" + doc.getText())
                    .collect(Collectors.joining("\n\n"));
            log.info("[RAG] 检索到 {} 个片段", results.size());
            return text;
        } catch (Exception e) {
            log.error("[RAG] 检索失败：{}", e.getMessage(), e);
            return "知识库检索失败（请检查 AI_DASHSCOPE_API_KEY 是否配置）：" + e.getMessage();
        }
    }
}
