package com.lrk.agent.core.rag;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * 课程24：Agentic RAG 示例配置。
 * <p>
 * 启动时把 classpath:knowledge/*.md 文档切片写入内存向量库，再把「知识检索」注册成工具，
 * 由 Agent 自主决定何时检索，而不是每次都强制拼接上下文。
 */
@Configuration
@Slf4j
public class RagAgentConfig {

    /**
     * 内存向量库（SimpleVectorStore），EmbeddingModel 由 DashScope 自动装配。
     */
    @Bean
    public SimpleVectorStore simpleVectorStore(EmbeddingModel embeddingModel) {
        SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
        List<Document> documents = loadDocuments();
        if (!documents.isEmpty()) {
            try {
                store.add(documents);
                log.info("[RAG] 已加载 {} 个知识切片到向量库", documents.size());
            } catch (Exception e) {
                log.warn("[RAG] 向量化失败（通常是 AI_DASHSCOPE_API_KEY 未配置），问答时将无法检索知识库：{}", e.getMessage());
            }
        }
        return store;
    }

    @Bean
    public ReactAgent ragAgent(ChatModel chatModel, KnowledgeRetrievalTool knowledgeRetrievalTool) throws GraphStateException {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(knowledgeRetrievalTool)
                .build()
                .getToolCallbacks();

        log.info("初始化 RAG Agent，注册工具数量：{}", tools.length);
        return ReactAgent.builder()
                .name("ragAgent")
                .description("基于本地知识库检索的 RAG Agent")
                .instruction("""
                        你是一个知识问答助手，回答 Spring AI Alibaba 相关问题时可以调用 retrieve_knowledge 工具检索知识库。
                        工作要求：
                        1. 先判断是否需要检索；涉及框架概念、用法、配置等问题时调用 retrieve_knowledge。
                        2. 回答必须基于检索到的内容，并用中文简洁表达；资料不足时直接说明资料未覆盖，不要编造。
                        3. 回答末尾列出参考的文件名（如果使用了检索结果）。
                        """)
                .model(chatModel)
                .tools(tools)
                .enableLogging(true)
                .build();
    }

    /**
     * 读取 classpath:knowledge/*.md 并按空行切成段落，每个段落作为一个知识切片。
     */
    private List<Document> loadDocuments() {
        List<Document> documents = new ArrayList<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources("classpath:knowledge/*.md");
            for (Resource resource : resources) {
                String text = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                String filename = resource.getFilename() == null ? "unknown" : resource.getFilename();
                String[] paragraphs = text.split("\\n\\s*\\n");
                for (String paragraph : paragraphs) {
                    String chunk = paragraph.trim();
                    if (chunk.length() < 20) {
                        continue;
                    }
                    documents.add(new Document(chunk, Map.of("source", filename)));
                }
            }
        } catch (IOException e) {
            log.error("[RAG] 读取知识文档失败：{}", e.getMessage(), e);
        }
        return documents;
    }
}
