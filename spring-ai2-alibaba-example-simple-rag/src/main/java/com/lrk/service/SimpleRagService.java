package com.lrk.service;

import com.lrk.config.RagConfig;
import com.lrk.dto.AskRequest;
import com.lrk.dto.DocumentChunkView;
import com.lrk.dto.IngestFileView;
import com.lrk.dto.IngestResult;
import com.lrk.dto.RagAnswer;
import com.lrk.dto.RetrieveRequest;
import com.lrk.dto.RetrieveResult;
import com.lrk.dto.SimpleRagMeta;
import com.lrk.util.DocumentParseUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 课程13：Redis Simple RAG 的解析、入库、检索与问答服务。
 */
@Slf4j
@Service
public class SimpleRagService {

    private static final int DEFAULT_TOP_K = 4;
    private static final double DEFAULT_THRESHOLD = 0.35;
    private static final int MAX_TOP_K = 10;

    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private final TokenTextSplitter textSplitter;
    private final DocumentParseUtil documentParseUtil;
    private final PathMatchingResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();
    private final AtomicReference<IngestResult> lastIngest = new AtomicReference<>();
    private final Map<String, String> sourceByHash = new HashMap<>();

    private final String apiKey;
    private final String chatModel;
    private final String embeddingModel;
    private final String indexName;

    public SimpleRagService(VectorStore vectorStore,
                            ChatClient simpleRagChatClient,
                            TokenTextSplitter textSplitter,
                            DocumentParseUtil documentParseUtil,
                            @Value("${spring.ai.dashscope.api-key:}") String apiKey,
                            @Value("${spring.ai.dashscope.chat.options.model:qwen-plus}") String chatModel,
                            @Value("${spring.ai.dashscope.embedding.model:text-embedding-v3}") String embeddingModel,
                            @Value("${spring.ai.vectorstore.redis.index-name:course13-simple-rag-index}") String indexName) {
        this.vectorStore = vectorStore;
        this.chatClient = simpleRagChatClient;
        this.textSplitter = textSplitter;
        this.documentParseUtil = documentParseUtil;
        this.apiKey = apiKey;
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.indexName = indexName;
        loadSourceIndex();
    }

    /**
     * 运行状态。不主动请求 Redis / 模型，避免健康检查产生费用。
     */
    public SimpleRagMeta meta() {
        return new SimpleRagMeta(StringUtils.hasText(apiKey), chatModel, embeddingModel, "RedisVectorStore", indexName, lastIngest.get());
    }

    /**
     * 重新加载 classpath:docs 下的全部示例文件。
     *
     * <p>片段 ID 由「文件名哈希 + 片段序号」生成，因此重复加载会先删除同一批 ID，
     * 不会把同一份文档反复追加进 Redis。</p>
     */
    public IngestResult ingest() throws IOException {
        ensureReady();
        long started = System.nanoTime();

        Resource[] resources = resourceResolver.getResources("classpath:docs/*");
        Arrays.sort(resources, Comparator.comparing(resource -> Objects.requireNonNullElse(resource.getFilename(), "")));

        List<Document> allChunks = new ArrayList<>();
        List<String> allIds = new ArrayList<>();
        List<IngestFileView> files = new ArrayList<>();

        for (Resource resource : resources) {
            String filename = resource.getFilename();
            if (!StringUtils.hasText(filename) || filename.startsWith(".")) {
                continue;
            }
            String type = Objects.requireNonNullElse(StringUtils.getFilenameExtension(filename), "").toLowerCase(Locale.ROOT);
            // 解析文档
            List<Document> parsed = documentParseUtil.parse(resource);
            // 切块
            List<Document> chunks = textSplitter.apply(parsed);
            // 文件名 MD5 前 8 位作为文件 ID 前缀
            String fileKey = DigestUtils.md5DigestAsHex(filename.getBytes(StandardCharsets.UTF_8)).substring(0, 8);

            int chunkIndex = 0;
            for (Document chunk : chunks) {
                if (!StringUtils.hasText(chunk.getText())) {
                    continue;
                }
                String id = "course13-" + fileKey + "-" + chunkIndex;
                Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());
                metadata.put("source", filename);
                metadata.put("fileType", type);
                metadata.put("chunkIndex", chunkIndex);
                metadata.put("course", "13");

                allChunks.add(Document.builder().id(id).text(chunk.getText()).metadata(metadata).build());
                allIds.add(id);
                chunkIndex++;
            }
            files.add(new IngestFileView(filename, type, resource.contentLength(), chunkIndex));
        }

        if (allChunks.isEmpty()) {
            throw new IllegalStateException("classpath:docs 下没有可解析的示例文档");
        }

        // 先删旧片段再写入，防止重复加载导致 Redis 中出现重复内容
        vectorStore.delete(allIds);
        vectorStore.add(allChunks);

        long elapsedMs = (System.nanoTime() - started) / 1_000_000;
        IngestResult result = new IngestResult("示例文档加载完成", files.size(), allChunks.size(), files, elapsedMs);
        lastIngest.set(result);
        return result;
    }

    /**
     * 纯向量检索，用于观察分块、相似度和召回结果。
     */
    public RetrieveResult retrieve(RetrieveRequest request) {
        ensureReady();
        String query = requireText(request == null ? null : request.query(), "query");
        int topK = normalizeTopK(request == null ? null : request.topK());
        double threshold = normalizeThreshold(request == null ? null : request.threshold());

        long started = System.nanoTime();
        // 相似度查询
        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(threshold)
                .build());
        List<DocumentChunkView> chunks = documents == null ? List.of() : documents.stream().map(this::toView).toList();
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;
        return new RetrieveResult(query, topK, threshold, chunks, elapsedMs);
    }

    /**
     * ChatClient + QuestionAnswerAdvisor：先检索 Redis，再把片段交给 qwen-plus 回答。
     */
    public RagAnswer ask(AskRequest request) {
        ensureReady();
        String question = requireText(request == null ? null : request.question(), "question");
        int topK = normalizeTopK(request == null ? null : request.topK());
        double threshold = normalizeThreshold(request == null ? null : request.threshold());

        // 创建 QuestionAnswerAdvisor 配置
        QuestionAnswerAdvisor advisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder()
                        .topK(topK)
                        .similarityThreshold(threshold)
                        .build())
                .build();

        long started = System.nanoTime();
        ChatClientResponse response = chatClient.prompt()
                .advisors(advisor)
                .user(question)
                .call()
                .chatClientResponse();

        String answer = response.chatResponse() == null ? "" : Objects.toString(response.chatResponse().getResult().getOutput().getText(), "");
        Object retrieved = response.chatResponse() == null ? null : response.chatResponse().getMetadata().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        List<DocumentChunkView> references = retrieved instanceof List<?> list ? list.stream()
                .filter(Document.class::isInstance)
                .map(Document.class::cast)
                .map(this::toView)
                .toList()
                : List.of();
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;
        return new RagAnswer(question, answer, references, elapsedMs);
    }

    public String prompt() {
        return RagConfig.SYSTEM_PROMPT;
    }

    /**
     * RedisVectorStore 默认只索引 content/embedding，未声明的 metadata 不会随检索返回。
     * 片段 ID 中带有文件名哈希和块序号，这里用 ID 回填来源，避免引用显示 unknown。
     */
    private DocumentChunkView toView(Document document) {
        String id = document.getId();
        Object sourceValue = document.getMetadata().get("source");
        String source = sourceValue == null ? sourceFromId(id) : sourceValue.toString();
        Object typeValue = document.getMetadata().get("fileType");
        String fileType = typeValue == null ? fileType(source) : typeValue.toString();
        Object indexValue = document.getMetadata().get("chunkIndex");
        Integer chunkIndex = indexValue instanceof Number number ? number.intValue() : chunkIndexFromId(id);
        return new DocumentChunkView(id, source, fileType, chunkIndex, document.getScore(), document.getText());
    }

    private void loadSourceIndex() {
        try {
            for (Resource resource : resourceResolver.getResources("classpath:docs/*")) {
                String filename = resource.getFilename();
                if (!StringUtils.hasText(filename) || filename.startsWith(".")) {
                    continue;
                }
                String hash = DigestUtils.md5DigestAsHex(filename.getBytes(StandardCharsets.UTF_8)).substring(0, 8);
                sourceByHash.put(hash, filename);
            }
        } catch (IOException ex) {
            log.warn("扫描 classpath:docs 失败，检索结果将无法回填来源", ex);
        }
    }

    private String sourceFromId(String id) {
        String prefix = "course13-";
        if (!id.startsWith(prefix)) {
            return "课程文档";
        }
        String rest = id.substring(prefix.length());
        int separator = rest.lastIndexOf('-');
        if (separator <= 0) {
            return "课程文档";
        }
        return sourceByHash.getOrDefault(rest.substring(0, separator), "课程文档");
    }

    private Integer chunkIndexFromId(String id) {
        int separator = id.lastIndexOf('-');
        if (separator < 0) {
            return null;
        }
        try {
            return Integer.parseInt(id.substring(separator + 1));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String fileType(String source) {
        String extension = StringUtils.getFilenameExtension(source);
        return extension == null ? "unknown" : extension.toLowerCase(Locale.ROOT);
    }

    private void ensureReady() {
        if (!StringUtils.hasText(apiKey)) {
            throw new RagKeyMissingException("未配置 AI_DASHSCOPE_API_KEY，无法调用百炼 Embedding / Chat 模型；请配置后重启后端");
        }
    }

    private String requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > 2_000) {
            throw new IllegalArgumentException(field + " 不能超过 2000 个字符");
        }
        return trimmed;
    }

    private int normalizeTopK(Integer value) {
        if (value == null) {
            return DEFAULT_TOP_K;
        }
        return Math.max(1, Math.min(MAX_TOP_K, value));
    }

    private double normalizeThreshold(Double value) {
        if (value == null) {
            return DEFAULT_THRESHOLD;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
