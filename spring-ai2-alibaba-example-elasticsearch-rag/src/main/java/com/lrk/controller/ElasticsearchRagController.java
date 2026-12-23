package com.lrk.controller;

import com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeRerankProperties;
import com.alibaba.cloud.ai.model.RerankModel;
import com.alibaba.cloud.ai.rag.advisor.HybridSearchAdvisor;
import com.alibaba.cloud.ai.rag.postretrieval.DashScopeRerankPostProcessor;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;
import com.alibaba.cloud.ai.rag.preretrieval.transformation.HyDeTransformer;
import com.alibaba.cloud.ai.rag.retrieval.search.HybridElasticsearchRetriever;
import com.alibaba.cloud.ai.rag.retrieval.search.HyDeRetriever;
import com.lrk.config.RagConfig;
import com.lrk.dto.DocumentView;
import com.lrk.dto.RagAnswer;
import com.lrk.service.DocumentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.expansion.MultiQueryExpander;
import org.springframework.ai.rag.preretrieval.query.transformation.CompressionQueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.RewriteQueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.TranslationQueryTransformer;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 课程18：ES 混合检索 RAG 接口。
 *
 * <p>四条演示链路共用一份索引与语料，区别只在检索方式：</p>
 * <ul>
 *   <li>/es/rag/* —— kNN 基线（QuestionAnswerAdvisor + ElasticsearchVectorStore）；</li>
 *   <li>/es/retriever/* 与 /es/component/* —— autoconfigure 装配的 HybridElasticsearchRetriever
 *       （BM25 + kNN，RRF 融合）与组件模式 HybridSearchAdvisor 完整链；</li>
 *   <li>/es/hyde/* —— HyDE 假设性文档检索；</li>
 *   <li>/es/rerank —— DashScope 精排演示。</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/es")
public class ElasticsearchRagController {

    private final DocumentService documentService;
    private final ChatClient ragChatClient;
    private final ChatClient.Builder chatClientBuilder;
    private final HybridElasticsearchRetriever hybridRetriever;
    private final HyDeRetriever hyDeRetriever;
    private final HyDeTransformer hyDeTransformer;
    private final RerankModel rerankModel;
    private final DashScopeRerankProperties dashScopeRerankProperties;

    /**
     * 构造器：集中注入本课程用到的全部 Bean，便于看清链路组成。
     *
     * @param documentService           文档 CRUD 与 kNN 检索服务
     * @param ragChatClient             kNN 基线问答 ChatClient（QuestionAnswerAdvisor，见 RagConfig）
     * @param chatClientBuilder         Spring AI 自动配置的 ChatClient 构建器， HyDE / component 链路用它在每次请求时临时构建独立客户端
     * @param hybridRetriever           混合检索器（BM25 + kNN，RRF 融合）， 由 spring-ai-alibaba-autoconfigure-rag-elasticsearch 依据 spring.ai.alibaba.rag.elasticsearch.* 自动装配（autoconfigure 模式）
     * @param hyDeRetriever             HyDE 检索器（自动装配）：先生成假设答案再做向量检索
     * @param hyDeTransformer           HyDE 改写器（自动装配）：把问题改写成一段「假设性文档」
     * @param rerankModel               DashScope 精排模型（gte-rerank），由 dashscope starter 装配
     * @param dashScopeRerankProperties DashScope 精排配置（spring.ai.dashscope.rerank.*），toOptions() 转成 DashScopeRerankOptions 传给精排处理器
     */
    public ElasticsearchRagController(DocumentService documentService,
                                      ChatClient ragChatClient,
                                      ChatClient.Builder chatClientBuilder,
                                      HybridElasticsearchRetriever hybridRetriever,
                                      HyDeRetriever hyDeRetriever,
                                      HyDeTransformer hyDeTransformer,
                                      RerankModel rerankModel,
                                      DashScopeRerankProperties dashScopeRerankProperties) {
        this.documentService = documentService;
        this.ragChatClient = ragChatClient;
        this.chatClientBuilder = chatClientBuilder;
        this.hybridRetriever = hybridRetriever;
        this.hyDeRetriever = hyDeRetriever;
        this.hyDeTransformer = hyDeTransformer;
        this.rerankModel = rerankModel;
        this.dashScopeRerankProperties = dashScopeRerankProperties;
    }

    // ---------------------------------------------------------------- 索引信息 / 语料管理

    /**
     * 索引信息：索引名、文档总数、当前检索模式。
     *
     * <p>前端页面顶部状态栏与连通性自检都用它：接口能返回，说明「ES 可达 + 向量库自动装配成功」。</p>
     *
     * @return indexName 索引名；documentCount 文档数；retrieverType 检索模式描述
     */
    @GetMapping("/index")
    public Map<String, Object> index() {
        return Map.of(
                "indexName", documentService.indexName(),
                "documentCount", documentService.countDocuments(),
                "retrieverType", "hybrid (BM25 + kNN, RRF fused)"
        );
    }

    /**
     * 纯 kNN 语义检索（对照基线）。
     *
     * <p>只走向量相似度（ElasticsearchVectorStore + text-embedding-v3），
     * 用来和混合检索对比召回差异：语义改写友好，但精确缩写词容易漏。</p>
     *
     * @param query 检索语句
     * @param topK  返回条数，默认 4
     * @return 按相似度降序的文档列表（含 score）
     */
    @GetMapping("/documents/search")
    public List<DocumentView> search(@RequestParam String query, @RequestParam(defaultValue = "4") int topK) {
        return documentService.searchTop(query, topK);
    }

    /**
     * 新增文档请求体：content 为正文，metadata 为任意键值（课程里常用 category / keyword）。
     */
    public record AddDocRequest(String content, Map<String, Object> metadata) {
    }

    /**
     * 新增文档：自动生成 UUID 作为文档 ID，经 embedding 后写入 ES 索引。
     *
     * <p>ES 默认 1 秒 refresh 间隔，写入后约 1 秒才能被检索到。</p>
     *
     * @param request 正文 + 元数据
     * @return 新文档 ID
     */
    @PostMapping("/documents")
    public Map<String, String> add(@RequestBody AddDocRequest request) {
        String id = documentService.addDocument(request.content(), request.metadata());
        return Map.of("id", id);
    }

    /**
     * 删除文档。
     *
     * @param id 文档 ID（新增接口返回的 id）
     * @return 被删除的 ID
     */
    @DeleteMapping("/documents/{id}")
    public Map<String, Object> delete(@PathVariable String id) {
        documentService.deleteDocument(id);
        return Map.of("deleted", id);
    }

    // ---------------------------------------------------------------- 检索模式对照（不经过大模型）

    /**
     * BM25 + kNN 混合检索（autoconfigure 装配的 HybridElasticsearchRetriever）。
     *
     * <p>内部流程：问题文本 → BM25 路走倒排索引（精确词强）→ kNN 路走向量检索（语义强）
     * → 按 spring.ai.alibaba.rag.elasticsearch.* 配置做 RRF 融合或加权合并 → 返回 top-k。</p>
     *
     * @param query 检索语句
     * @return 融合排序后的文档列表
     */
    @GetMapping("/retriever/hybrid")
    public List<DocumentView> hybridRetrieve(@RequestParam String query) {
        // 入参是 org.springframework.ai.rag.Query 对象，不是字符串
        return hybridRetriever.retrieve(Query.builder().text(query).build()).stream().map(DocumentView::from).toList();
    }

    /**
     * HyDE 检索：先让模型根据问题生成一段「假设性答案」，再用假设答案的向量去检索真实文档。
     *
     * <p>适合「问题短、文档长」的口语化指代问题；代价是每次检索多一次模型调用。
     * 想看生成的假设文档原文，用 /es/transform/hyde。</p>
     *
     * @param query 用户问题
     * @return 用假设答案召回的文档列表
     */
    @GetMapping("/retriever/hyde")
    public List<DocumentView> hydeRetrieve(@RequestParam String query) {
        log.info("hydeRetrieve query: {}", query);
        // hyDeRetriever 内部调用 hyDeTransformer.transform()
        return hyDeRetriever.retrieve(Query.builder()
                        .text(query)
                        .build()
                )
                .stream()
                .map(DocumentView::from)
                .toList();
    }

    /**
     * 查看 HyDE 为问题生成的「假设性文档」原文（教学用：直观理解 HyDE 到底改写了什么）。
     *
     * @param query 用户问题
     * @return original 原问题；hypotheticalDocument 模型生成的假设文档
     */
    @GetMapping("/transform/hyde")
    public Map<String, String> hydeTransform(@RequestParam String query) {
        log.info("hydeTransform query: {}", query);
        Query transformed = hyDeTransformer.transform(Query.builder().text(query).build());
        return Map.of("original", query, "hypotheticalDocument", transformed.text());
    }

    /**
     * DashScope 精排演示：kNN 粗排候选集 → gte-rerank 交叉编码打分 → 按相关性重排。
     *
     * <p>精排是「问题 + 文档」成对打分（比向量余弦更准），通常对 top 10~50 候选做精排，
     * 取前几条进提示词。注意 rerankOptions 来自配置类 toOptions()（2.1.0.1 的 API）。</p>
     *
     * @param query 检索语句
     * @param topK  粗排候选集大小，默认 6
     * @return 重排后的文档列表
     */
    @GetMapping("/rerank")
    public List<DocumentView> rerank(@RequestParam String query, @RequestParam(defaultValue = "6") int topK) {
        // 第一步：kNN 粗排，先拿一批候选集
        List<Document> candidates = documentService.searchDocuments(query, topK);
        // 第二步：构造精排处理器（rerank 模型 + spring.ai.dashscope.rerank.* 配置）
        DashScopeRerankPostProcessor rerankPostProcessor = DashScopeRerankPostProcessor.builder()
                .rerankModel(rerankModel)
                .rerankOptions(dashScopeRerankProperties.toOptions())
                .build();
        // 第三步：对候选集做交叉打分重排
        return rerankPostProcessor.process(Query.builder().text(query).build(), candidates).stream().map(DocumentView::from).toList();
    }

    // ---------------------------------------------------------------- RAG 问答：kNN 基线

    /**
     * 查看系统提示词（教学用：RAG 的「行为约束」层，和检索资料共同决定答案质量）。
     *
     * @return 当前生效的系统提示词原文
     */
    @GetMapping("/rag/prompt")
    public String prompt() {
        return RagConfig.SYSTEM_PROMPT;
    }

    /**
     * kNN 基线同步问答（与课程11同款链路，作为混合检索的对照）。
     *
     * <p>流程：QuestionAnswerAdvisor 先用问题向量检索 ES（topK=4、阈值 0.35），
     * 把命中片段拼进提示词交给大模型；答案与「本次实际命中的资料」一并返回。</p>
     *
     * @param question 用户问题
     * @return answer 模型答案；references Advisor 本次命中的参考资料
     */
    @GetMapping("/rag/chat")
    public RagAnswer chat(@RequestParam String question) {
        // call() 同步调用；chatClientResponse 里既有模型输出也有 Advisor 附加的元数据
        ChatClientResponse response = ragChatClient.prompt().user(question).call().chatClientResponse();

        // 1) 取模型文本输出
        String answer = response.chatResponse() == null ? "" : Objects.toString(response.chatResponse().getResult().getOutput().getText(), "");

        // 2) 从响应元数据里取 QuestionAnswerAdvisor 命中的文档（key 为 RETRIEVED_DOCUMENTS）
        Object retrieved = response.chatResponse() == null ? null : response.chatResponse().getMetadata().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);

        // 3) 元数据里是 Object，需要安全转回 List<Document>；类型不符时给空列表
        List<DocumentView> references = retrieved instanceof List<?> list
                ? list.stream()
                .filter(Document.class::isInstance)
                .map(Document.class::cast)
                .map(DocumentView::from)
                .toList()
                : List.of();

        return new RagAnswer(answer, references);
    }

    /**
     * kNN 基线流式问答：SSE 逐段返回模型输出，前端打字机效果。
     *
     * <p>流式响应只包含答案文本；命中资料由前端先调 /es/documents/search 单独展示。</p>
     *
     * @param question 用户问题
     * @return 答案文本流
     */
    @GetMapping(value = "/rag/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@RequestParam String question) {
        return ragChatClient.prompt()
                .user(question)
                .stream()
                .content();
    }

    // ---------------------------------------------------------------- RAG 问答：HyDE 链路

    /**
     * HyDE 链路流式问答：手工检索 + 拼【参考资料】。
     *
     * <p>与 kNN 基线的差别在检索段：先用 HyDE 把问题改写成「假设性答案」再检索，
     * 之后由我们手动把片段拼进 user 消息（不走 Advisor 自动拼装），便于看清 RAG 拼装过程。</p>
     *
     * @param question 用户问题
     * @return 答案文本流
     */
    @GetMapping(value = "/hyde/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> hydeStream(@RequestParam String question) {
        // 第一步：HyDE 检索（内部含一次「生成假设答案」的模型调用）
        List<Document> docs = hyDeRetriever.retrieve(Query.builder().text(question).build());
        // 第二步：把命中片段编号拼成【参考资料】文本块，随问题一起交给模型
        return chatClientBuilder.build()
                .prompt()
                .system(RagConfig.SYSTEM_PROMPT)
                .user(question + "\n\n【参考资料】\n" + context(docs))
                .stream()
                .content();
    }

    // ---------------------------------------------------------------- RAG 问答：component 模式完整链

    /**
     * HybridSearchAdvisor 完整链（参考官方 rag-component-example）。
     *
     * <p>链路顺序（每一环都是一次额外的模型调用，延迟明显高于 kNN 基线，但召回质量最稳）：</p>
     * <ol>
     *   <li>查询改写：RewriteQueryTransformer 补全指代、CompressionQueryTransformer 压缩历史、
     *       TranslationQueryTransformer 统一成中文；Advisor 在 before() 里会把 HyDE 追加为最后一个改写器；</li>
     *   <li>多查询扩展：MultiQueryExpander 把一问扩成 3 个不同角度的查询；</li>
     *   <li>混合检索：BM25 + kNN 两路召回 + RRF 融合；</li>
     *   <li>精排：DashScope gte-rerank 交叉打分重排后进提示词（经 documentPostProcessors 生效）。</li>
     * </ol>
     *
     * <p>两个必踩的坑（见 HybridSearchAdvisor.before 源码）：
     * ① queryTransformers / documentPostProcessors 必须传<b>可变列表</b>，Advisor 会向其 add 元素；
     * ② documentPostProcessors 必须非空，否则检索文档不会进入提示词（精排也被跳过），
     * 因此 rerank 处理器直接放进该列表，而不是通过 dashScopeRerankPostProcessor() 传入
     * （后者只在列表非空时才被追加，且同传会重复精排）。</p>
     *
     * @param question 用户问题
     * @return 答案文本流
     */
    @GetMapping(value = "/component/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> componentStream(@RequestParam String question) {
        // 1) 查询改写器组：补全指代 / 压缩冗余 / 翻译成中文
        // 注意：必须传可变列表（ArrayList）——HybridSearchAdvisor.before() 会向该列表 add(hyDeTransformer)
        List<QueryTransformer> queryTransformers = new ArrayList<>();
        queryTransformers.add(RewriteQueryTransformer.builder().chatClientBuilder(chatClientBuilder).build());  // 改写
        queryTransformers.add(CompressionQueryTransformer.builder().chatClientBuilder(chatClientBuilder).build()); // 压缩
        queryTransformers.add(TranslationQueryTransformer.builder() // 翻译
                .chatClientBuilder(chatClientBuilder)
                .targetLanguage("Chinese")
                .build());

        // 2) 多查询扩展：一个问题扩成 3 个不同角度的查询，提升召回覆盖面
        MultiQueryExpander multiQueryExpander = MultiQueryExpander.builder()
                .numberOfQueries(3)
                .chatClientBuilder(chatClientBuilder)
                .build();

        // 3) 精排处理器：混合检索结果由 gte-rerank 重排后再进提示词
        DashScopeRerankPostProcessor rerankPostProcessor = DashScopeRerankPostProcessor.builder()
                .rerankModel(rerankModel)
                .rerankOptions(dashScopeRerankProperties.toOptions())
                .build();

        // 精排处理器放进可变列表传入：列表为空时 Advisor 会跳过整个后处理阶段，检索文档将不会进入提示词
        List<DocumentPostProcessor> documentPostProcessors = new ArrayList<>();
        documentPostProcessors.add(rerankPostProcessor);

        // 4) 五段式 Advisor：改写（追加 HyDE）→ 扩展 → 混合检索 → 精排
        HybridSearchAdvisor hybridSearchAdvisor = HybridSearchAdvisor.builder()
                .queryTransformers(queryTransformers)   // 检索前处理器：查询改写组
                .queryExpander(multiQueryExpander)      // 检索中处理器：多查询扩展
                .hyDeTransformer(hyDeTransformer)
                .hybridDocumentRetriever(hybridRetriever)
                .documentPostProcessors(documentPostProcessors) // 检索后处理器：精排
                .build();

        // 5) 发起对话：Advisor 会在模型调用前完成整条检索链，把资料注入提示词 （queryTransformers 已含 HyDE 环节——Advisor 在 before() 里把它追加进列表）
        return chatClientBuilder.build()
                .prompt()
                .system(RagConfig.SYSTEM_PROMPT)
                .user(question)
                .advisors(hybridSearchAdvisor)
                .stream()
                .content();
    }

    /**
     * 把命中文档编号拼成提示词里的【参考资料】文本块。
     *
     * <p>格式形如「[1] 文档正文\n[2] …」，序号供模型在答案里标注引用来源。</p>
     *
     * @param docs 检索命中的文档
     * @return 编号后的参考资料文本
     */
    private String context(List<Document> docs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < docs.size(); i++) {
            sb.append('[').append(i + 1).append("] ").append(docs.get(i).getText()).append('\n');
        }
        return sb.toString();
    }
}
