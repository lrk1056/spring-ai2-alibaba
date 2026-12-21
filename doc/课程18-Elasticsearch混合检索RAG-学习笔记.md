# 课程18：Elasticsearch 混合检索 RAG 学习笔记

## 1. 课程目标与知识点

课程11 的 Milvus RAG 只有一条检索链路（纯 kNN 向量检索）。本课引入 **Elasticsearch**，在同一份索引上演示多条检索链路，并对照它们的召回差异：

- **kNN 基线**：`ElasticsearchVectorStore` + `QuestionAnswerAdvisor`，与课程11同款，作为对照组。
- **混合检索（Hybrid Retrieval）**：`HybridElasticsearchRetriever` 把 **BM25（关键词）** 与 **kNN（语义）** 两路召回用 **RRF（倒数排名融合）** 合并，一条查询同时覆盖精确词与同义改写。
- **HyDE（Hypothetical Document Embeddings）**：先让大模型根据问题生成一段「假设性答案」，再用它做向量检索，缓解问题短、文档长的语义鸿沟。
- **精排（Rerank）**：`DashScopeRerankPostProcessor` 用 gte-rerank 交叉编码模型对候选集重排。
- **组件模式 vs 自动配置模式**：`HybridSearchAdvisor` 五段式链（改写 → 多查询扩展 → HyDE → 混合检索 → 精排）与 `spring.ai.alibaba.rag.elasticsearch.*` 纯配置两条路径的取舍。

本课代码参考官方示例 `rag-elasticsearch-autoconfigure-example`（纯配置）与 `rag-component-example`（组件装配）。

## 2. 运行环境与依赖

### 2.1 环境要求

| 组件 | 要求 |
|---|---|
| JDK | 21 |
| Spring Boot | 4.2.0 |
| Spring AI | 2.1.0 |
| Spring AI Alibaba | 2.1.0.1（extensions BOM 提供 RAG ES 构件） |
| Elasticsearch | 8.x/9.x 单节点，默认 `localhost:9200` |
| DashScope | 环境变量 `AI_DASHSCOPE_API_KEY`（chat qwen-plus、embedding text-embedding-v3、rerank 默认模型） |

本地起一个无认证单节点 ES 即可：

```bash
docker run -d --name es -p 9200:9200 \
  -e discovery.type=single-node \
  -e xpack.security.enabled=false \
  elasticsearch:8.18.0
```

### 2.2 Maven 依赖

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-elasticsearch</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-elasticsearch-store</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-autoconfigure-vector-store-elasticsearch</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-vector-store-advisor</artifactId>
</dependency>

<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-autoconfigure-rag-elasticsearch</artifactId>
</dependency>

<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-rag</artifactId>
</dependency>
```

> **踩坑记录**：
> 1. Spring AI 2.1.0 中 `QuestionAnswerAdvisor` 位于 `spring-ai-vector-store-advisor`（同课程11）。
> 2. elasticsearch-java 9.x 中 `ElasticsearchException` 从根包挪到了 `co.elastic.clients.elasticsearch._types`。
> 3. 官方示例基于旧版本 RAG 构件，`DashScopeRerankProperties.getOptions()` 返回嵌套 `Options`；
>    在 2.1.0.1 里要用 **`toOptions()`** 才能得到 `DashScopeRerankOptions`。
> 4. `Retriever.retrieve(...)` 的入参是 `org.springframework.ai.rag.Query`（`Query.builder().text(...).build()`），不是字符串。
> 5. `HybridSearchAdvisor.before()` 会向传入的 `queryTransformers` / `documentPostProcessors` 列表 `add()` 元素：
>    传 `List.of(...)` 不可变列表会在流式问答时抛 `UnsupportedOperationException`；且 `documentPostProcessors`
>    为空时检索文档不会进入提示词（精排被跳过）。两个列表都必须是 `ArrayList` 并把精排处理器放进去，
>    不再调用 `.dashScopeRerankPostProcessor(...)`。

## 3. YAML 配置

```yaml
spring:
  # Boot 自动装配 co.elastic.clients.elasticsearch.ElasticsearchClient
  elasticsearch:
    uris: http://localhost:9200

  ai:
    dashscope:
      chat.options.model: qwen-plus
      embedding.options.model: text-embedding-v3   # 1024 维

    vectorstore:
      elasticsearch:
        initialize-schema: true                    # 启动自动建索引
        index-name: spring_ai2_alibaba_course18
        similarity: cosine
        dimensions: 1024                           # 必须与 embedding 维度一致

    # 混合检索自动配置（autoconfigure 模式的全部开关都在这里）
    alibaba:
      rag:
        elasticsearch:
          retriever-type: hybrid      # bm25 / knn / hybrid
          top-k: 5
          use-rrf: true               # true=RRF 融合；false=按 knn-bias/bm25-bias 加权
          recall:
            similarity-threshold: 0.2 # kNN 召回相似度阈值
            neighbors-num: 50
            candidate-num: 100
          rrf:
            rank-constant: 60        # RRF 的 k，越大各路排名差距越平缓
            rank-window-size: 50
```

`use-rrf=true` 与 `false` 的区别：RRF 只看排名（`1/(k+rank)` 累加），不需要把 BM25 分数和余弦相似度换算到同一量纲；加权模式则直接按 `knn-bias`/`bm25-bias` 线性加权。

## 4. 工程结构与接口

```
spring-ai2-alibaba-example-elasticsearch-rag
├── api.http
└── src/main/java/com/lrk
    ├── ElasticsearchRagApplication.java
    ├── config/RagConfig.java          # 系统提示词 + QuestionAnswerAdvisor 的 kNN 基线 ChatClient
    ├── config/DocumentSeeder.java     # 索引为空时写入 6 篇课程语料
    ├── service/DocumentService.java   # VectorStore CRUD + ES count API
    ├── controller/ElasticsearchRagController.java
    └── dto/{DocumentView,RagAnswer}.java
```

| 接口 | 链路 | 说明 |
|---|---|---|
| `GET /es/index` | - | 索引名 + 文档数 |
| `GET /es/documents/search` | kNN | 纯向量检索对照基线 |
| `POST /es/documents`、`DELETE /es/documents/{id}` | - | 语料写入 / 删除 |
| `GET /es/retriever/hybrid` | autoconfigure | BM25+kNN+RRF 融合召回 |
| `GET /es/transform/hyde`、`/es/retriever/hyde` | HyDE | 查看假设文档 / 假设文档检索 |
| `GET /es/rerank` | Rerank | kNN 粗排 → gte-rerank 重排 |
| `GET /es/rag/chat`、`/es/rag/chat/stream` | kNN 基线问答 | QuestionAnswerAdvisor |
| `GET /es/hyde/chat/stream` | HyDE 问答 | 手工检索 + 拼【参考资料】 |
| `GET /es/component/chat/stream` | component 完整链 | HybridSearchAdvisor 五段式 |

前端页面 `/class18`（源码 `EsRagView.vue`，接口前缀 `/api/class18` → `localhost:8100`）提供：索引状态、四种检索模式对照（kNN / BM25+kNN / HyDE / Rerank）、语料写入、三条问答链路切换的流式对话。页面采用标签页布局；每个模式标签与操作按钮都标注了对应的后端 endpoint 徽标，并在「后端流程」条中逐步展示该按钮触发的实现链路（带 `LLM` 高亮标记的环节会发生真实模型调用，是调试耗时的重点）。

## 5. 核心实现讲解

### 5.1 autoconfigure 模式：一段配置拿到混合检索器

依赖 `spring-ai-alibaba-autoconfigure-rag-elasticsearch` 后，`HybridElasticsearchRetriever`、`HyDeRetriever`、`HyDeTransformer` 三个 Bean 已按 `spring.ai.alibaba.rag.elasticsearch.*` 装配好，Controller 直接注入：

```java
@GetMapping("/retriever/hybrid")
public List<DocumentView> hybridRetrieve(@RequestParam String query) {
    return hybridRetriever.retrieve(Query.builder().text(query).build())
            .stream().map(DocumentView::from).toList();
}
```

`retriever-type` 切成 `bm25` / `knn` 即可得到单路检索器，适合做消融实验。

### 5.2 component 模式：HybridSearchAdvisor 五段式链

```java
// queryTransformers / documentPostProcessors 必须是可变列表（ArrayList），原因见下方两个坑
HybridSearchAdvisor.builder()
        .queryTransformers(queryTransformers)          // 1) 查询改写（ArrayList；Advisor 会追加 HyDE）
        .queryExpander(multiQueryExpander)             // 2) 一问扩多问
        .hyDeTransformer(hyDeTransformer)              //    生成假设文档（追加为最后一个改写器）
        .hybridDocumentRetriever(hybridRetriever)      // 3) BM25+kNN+RRF
        .documentPostProcessors(postProcessors)        // 4) 精排（ArrayList 且必须非空）
        .build();
```

五个环节每一步都是一次额外的模型调用，质量最稳但延迟最高——前端把它单独作为一个可切换的问答模式。

**两个必踩的坑（`HybridSearchAdvisor.before` 源码行为，2.1.0.1 实测）**：

1. `before()` 会直接向 `queryTransformers` / `documentPostProcessors` 执行 `add()`（把 `hyDeTransformer`、`dashScopeRerankPostProcessor` 追加进去）。传 `List.of(...)` 这种不可变列表会抛
   `UnsupportedOperationException: ImmutableCollections$AbstractImmutableCollection.add`。
   **修复**：改传 `new ArrayList<>()`。
2. 后处理阶段有 `if (!CollectionUtils.isEmpty(documentPostProcessors))` 判断：列表为空时整个阶段被跳过，
   `resultDocuments` 保持为空——**检索文档不会进入提示词，精排也被静默跳过**。
   所以 `dashScopeRerankPostProcessor` 要放进 `documentPostProcessors` 列表传入，
   而不是只调 `.dashScopeRerankPostProcessor(...)`（列表为空时它不生效；两者同传且列表非空时会重复精排）。

### 5.3 HyDE：用「假设答案」当查询向量

```java
Query hypothetical = hyDeTransformer.transform(Query.builder().text(question).build());
// hypothetical.text() 就是模型脑补的那段答案；把它向量化去检索真实文档
hyDeRetriever.retrieve(Query.builder().text(question).build());
```

实验方法：页面检索区切到「HyDE 检索」，先看黄色框里的假设文档长什么样，再看召回与 kNN 基线的差异。对「那个先用大模型补全假设答案再搜文档的方法叫什么？」这类口语化指代，HyDE 通常比直接检索命中更准。

### 5.4 语料初始化

`DocumentSeeder` 在索引为空时写入 6 篇语料（混合检索 / RRF / ES retriever / HyDE / Rerank / spring-ai-alibaba），每篇 metadata 带 `category` 与 `keyword`，保证 BM25 与 kNN 两路各有强项语料，便于观察融合效果。

### 5.5 对应 ES 的索引结构

```json
{
  "spring_ai2_alibaba_course18": {
    "aliases": {},
    "mappings": {
      "properties": {
        "content": {
          "type": "text",
          "fields": {
            "keyword": {
              "type": "keyword",
              "ignore_above": 256
            }
          }
        },
        "embedding": {
          "type": "dense_vector", // 稠密向量
          "dims": 1024,           // 1024维度 必须与 embedding.options.model 一致
          "index": true,          // 开启索引，ES 构建专门的数据结构来支持 knn 近邻搜索
          "similarity": "cosine", // 相似度：余弦相似度
          "index_options": {
            "type": "bbq_hnsw",   // 索引类型：结合 bbq 压缩技术的二值量化的 hnsw 算法
            "m": 16,              // 构建hnsw 索引时，每个节点的最大连接数
            "ef_construction": 100, // 构建索引时为每个新节点寻找最近邻的候选集大小
            "rescore_vector": {   // 重排序配置
              "oversample": 3       // 过采样倍数
            }
          }
        },
        "id": {
          "type": "text",
          "fields": {
            "keyword": {
              "type": "keyword",
              "ignore_above": 256
            }
          }
        },
        "metadata": {
          "properties": {
            "category": {
              "type": "text",
              "fields": {
                "keyword": {
                  "type": "keyword",
                  "ignore_above": 256
                }
              }
            },
            "keyword": {
              "type": "text",
              "fields": {
                "keyword": {
                  "type": "keyword",
                  "ignore_above": 256
                }
              }
            }
          }
        }
      }
    },
    "settings": {
      "index": {
        "routing": {
          "allocation": {
            "include": {
              "_tier_preference": "data_content"
            }
          }
        },
        "number_of_shards": "1",
        "provided_name": "spring_ai2_alibaba_course18",
        "creation_date": "1797774718859",
        "number_of_replicas": "1",
        "uuid": "2IDWHx-STAy3v-femuR0bQ",
        "version": {
          "created": "9111002"
        }
      }
    }
  }
}
```


### 5.6 查看每次 LLM 调用的请求与响应（SimpleLoggerAdvisor）

课程里很多链路会「隐式」调用大模型：HyDE 生成假设文档、多查询扩展把一问变三问、查询改写器补全指代……这些都发生在 `HyDeTransformer` / `MultiQueryExpander` 等组件**内部**。想看到这些调用的请求提示词与响应内容，用 Spring AI 自带的 `SimpleLoggerAdvisor`，但要挂对位置。

**原理：Advisor 只作用于它挂载的那条 ChatClient 调用链。** `HyDeTransformer` 内部是拿传入的 `ChatClient.Builder` 自己 build 客户端再调模型——挂在你自己的 `ragChatClient` 上的任何 Advisor 都看不到它。所以本课在 `RagConfig` 里**覆盖了共享的 `ChatClient.Builder`**（Spring AI 自动配置的 Builder 是 `prototype + @ConditionalOnMissingBean`，自定义后自动配置退让），把 `SimpleLoggerAdvisor` 作为默认 Advisor 挂上去：

```java
@Bean
@Scope("prototype")
public ChatClient.Builder chatClientBuilder(DashScopeChatModel chatModel) {
    return ChatClient.builder(chatModel)
            .defaultAdvisors(SimpleLoggerAdvisor.builder()
                    .requestToString(RagConfig::formatRequest)      // 按 [角色] 内容逐行打印提示词
                    .responseToString(RagConfig::formatResponse)    // 打印模型文本输出
                    // order 取大值 → 排在链最内层（最靠近模型）：
                    // QuestionAnswerAdvisor(order=0) 注入完检索文档后，记录到的才是最终提示词
                    .order(100)
                    .build());
}
```

`ragChatClient` 也从这个 Builder 构建（再追加 `defaultSystem` 与 QuestionAnswerAdvisor），于是四条链路的每次 LLM 调用——包括 HyDE 内部那次——都会打印。注意 Builder 是 prototype：`ragChatClient` 里追加的 `defaultSystem` 只污染它自己那份实例，不会串到 HyDE 的调用里。

**开启日志级别**（application.yaml）：

```yaml
logging:
  level:
    org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor: DEBUG
```

**调用 `GET /es/transform/hyde?query=...` 时的日志样例**：

```text
request: 
===== 模型调用请求 =====
[SYSTEM] 你是「Spring AI Alibaba + Elasticsearch 课程资料」问答助手……
[USER] 请围绕「那个先用大模型补全假设答案再搜文档的方法叫什么？」写一段 100 字左右的假设性答案……
response: 
===== 模型调用响应 =====
那个方法叫 HyDE（Hypothetical Document Embeddings）……
```

这条日志就是「发给模型的最终 Prompt」和「模型返回的原文」——排查检索注入是否生效、改写是否跑偏、token 是否超限，都以它为准。`requestToString` / `responseToString` 是可插拔的：想看结构化的 ChatResponse（含 usage、finishReason）可以改回默认格式化器。

## 6. 实验步骤（对照 api.http）

1. 起 ES（2.1 节命令）+ `export AI_DASHSCOPE_API_KEY=sk-xxx`。
2. `mvn -pl spring-ai2-alibaba-example-elasticsearch-rag spring-boot:run`，前端 `npm run dev` 后打开 `/class18`。
3. `GET /es/index` 确认索引已建、语料 6 篇。
4. 同一句「RRF 是怎么把 BM25 和 kNN 两路结果合并的？」分别跑四种检索模式，比较命中与得分：
   - kNN：语义最相关的排在前面，但精确缩写词（如 ELSEC）可能漏；
   - BM25+kNN：两路都能进候选，RRF 后顺序更稳；
   - HyDE：看假设文档 → 召回；
   - Rerank：同一批候选重排后顺序变化。
5. 问答区分别用 kNN 基线与 component 完整链问同一个问题，感受延迟与答案质量差异。
6. 写入一篇新语料（约 1 秒后可检索），验证索引与向量化链路。

## 7. 常见问题

- **启动报 index_not_found / 连接拒绝**：ES 没起或端口不对；`curl localhost:9200` 应返回版本信息。
- **维度不匹配**：`dimensions: 1024` 必须等于 embedding 输出维度；换 v1/v2（1536 维）要同步改配置并重建索引。
- **混合检索空结果**：`recall.similarity-threshold` 调太高会过滤掉所有 kNN 候选；课程里设 0.2。
- **component 链很慢**：正常——一次问答包含改写、扩展、HyDE 等多次模型调用，加上 rerank 网络往返。
- **重启后语料重复**：`DocumentSeeder` 只在索引为空时写入；如手动删过语料再重启会重新补齐。
