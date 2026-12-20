package com.lrk.knowledge.service;

import com.alibaba.cloud.ai.advisor.DocumentRetrievalAdvisor;
import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeCloudStore;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeDocumentCloudReader;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeDocumentRetriever;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeDocumentRetrieverOptions;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeStoreOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.SystemPromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 百炼云端知识库 RAG：上传并解析文档，写入 DashScope 云端向量库，
 * 再用 DocumentRetrievalAdvisor 检索并生成回答。
 */
@Service
public class CloudKnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(CloudKnowledgeService.class);

    /** 百炼云端知识库索引名，按课程单独隔离 */
    public static final String INDEX_NAME = "course14-knowledge";

    private static final String SYSTEM_PROMPT = """
            请只依据下面的检索资料回答用户问题。
            如果资料中没有答案，请明确说明“知识库中没有足够资料”，不要编造。
            ---------------------
            {question_answer_context}
            ---------------------
            """;

    private final ChatClient chatClient;

    private final DashScopeApi dashScopeApi;

    private final Resource sampleDocument;

    public CloudKnowledgeService(@Qualifier("dashScopeChatModel") ChatModel chatModel,
                                 DashScopeApi dashScopeApi,
                                 @Value("classpath:/data/spring_ai_alibaba_quickstart.pdf") Resource sampleDocument) {
        DocumentRetriever retriever = new DashScopeDocumentRetriever(dashScopeApi, DashScopeDocumentRetrieverOptions.builder().indexName(INDEX_NAME).build());

        this.chatClient = ChatClient.builder(chatModel).defaultAdvisors(new DocumentRetrievalAdvisor(retriever, new SystemPromptTemplate(SYSTEM_PROMPT))).build();
        this.dashScopeApi = dashScopeApi;
        this.sampleDocument = sampleDocument;
    }

    /**
     * 将示例 PDF 解析为文档并写入百炼云端知识库。
     *
     * @return 本次写入的文档片段数
     */
    public int importDocuments() {
        Path tempFile = copyToTempFile();
        List<Document> documents = new DashScopeDocumentCloudReader(tempFile.toString(), this.dashScopeApi, null).get();

        VectorStore vectorStore = new DashScopeCloudStore(this.dashScopeApi, new DashScopeStoreOptions(INDEX_NAME));
        vectorStore.add(documents);
        log.info("课程14知识库导入完成，index={}，documents={}", INDEX_NAME, documents.size());
        return documents.size();
    }

    /**
     * 基于云端知识库进行流式问答。
     *
     * @param message 用户问题
     * @return 聊天响应流
     */
    public Flux<ChatResponse> generate(String message) {
        return this.chatClient.prompt().user(message).stream().chatResponse();
    }

    private Path copyToTempFile() {
        try (InputStream inputStream = this.sampleDocument.getInputStream()) {
            Path tempFile = Files.createTempFile("course14-knowledge-", ".pdf");
            tempFile.toFile().deleteOnExit();
            Files.copy(inputStream, tempFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return tempFile;
        }
        catch (IOException ex) {
            throw new IllegalStateException("读取示例 PDF 失败", ex);
        }
    }
}
