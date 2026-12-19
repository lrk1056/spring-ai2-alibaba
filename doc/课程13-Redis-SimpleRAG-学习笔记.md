# 课程13：Redis Simple RAG —— 多格式文档、分块、检索与问答

> 目标：用最小的工程闭环讲清 RAG 的四个动作——**解析文档 → 分块 → 写入向量库 → 检索增强生成**。
>
> 参考工程：`spring-ai2-example/spring-ai2-example-simple-rag`。本课程保留它的 Redis 向量库方案，
> 补齐了稳定的片段 ID、幂等入库、统一错误响应、前端页面和课程文档。

---

## 1. Simple RAG 是什么

RAG（Retrieval-Augmented Generation，检索增强生成）不是让模型“记住”资料，而是每次回答前先从知识库
检索相关片段，再把片段作为上下文交给模型。

本课程只实现最基础的一条链路：

```text
MD / PDF / DOCX / TXT
        │
        ▼
DocumentReader（Markdown / Tika）
        │
        ▼
TokenTextSplitter（约 400 tokens，50 重叠）
        │
        ▼
EmbeddingModel（text-embedding-v3，1024 维）
        │
        ▼
RedisVectorStore（RediSearch + HNSW）
        │
        ▼
SearchRequest / QuestionAnswerAdvisor
        │
        ▼
qwen-plus 生成答案 + references 溯源
```

### 与课程 11 的区别

| 维度 | 课程 11 Milvus RAG | 课程 13 Redis Simple RAG |
|---|---|---|
| 向量库 | Milvus Standalone | Redis Stack（RediSearch） |
| 重点 | Collection / Schema / 文档 CRUD / RAG | 多格式解析 / 分块 / 批量 Embedding / 最小闭环 |
| 入库方式 | 手工新增、seed | 扫描 `classpath:docs` 批量入库 |
| 适用 | 生产中大型向量检索 | 快速验证、课程演示、轻量知识库 |

---

## 2. 工程结构

```text
spring-ai2-alibaba-example-simple-rag/
├── pom.xml
├── api.http
└── src/main
    ├── java/com/lrk
    │   ├── SimpleRagApplication.java
    │   ├── config/RagConfig.java              # ChatClient / Splitter / BatchingStrategy
    │   ├── controller/
    │   │   ├── SimpleRagController.java
    │   │   └── SimpleRagExceptionHandler.java
    │   ├── dto/                               # 请求、响应、错误
    │   ├── service/SimpleRagService.java      # 入库、检索、问答
    │   └── util/DocumentParseUtil.java        # MD / PDF / DOCX / TXT
    └── resources
        ├── application.yaml
        └── docs/                              # 4 个示例文档
```

端口：**8095**。前端路由：`/class13`。

---

## 3. 依赖与配置

### 3.1 Maven 依赖

```xml
<dependency>
    <groupId>com.alibaba.cloud.ai</groupId>
    <artifactId>spring-ai-alibaba-starter-dashscope</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-vector-store-redis</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-vector-store-advisor</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-markdown-document-reader</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-tika-document-reader</artifactId>
</dependency>

<!-- Tika 4.0.0 需要 commonmark 0.30.0；覆盖 Markdown Reader 带来的 0.22.0 -->
<dependency>
    <groupId>org.commonmark</groupId>
    <artifactId>commonmark</artifactId>
    <version>0.30.0</version>
</dependency>
```

`spring-boot-starter-data-redis` 排除了默认的 Lettuce，并引入 Jedis，因为 2.1.0 的
`RedisVectorStoreAutoConfiguration` 依赖 `JedisConnectionFactory`。

### 3.2 Redis 必须是 Redis Stack

普通 Redis 没有 RediSearch 模块，执行 `FT.CREATE` 会失败。课程使用 Redis Stack：

```bash
docker run -d --name redis-stack \
  -p 6379:6379 -p 8001:8001 \
  redis/redis-stack:latest
```

确认模块可用：

```bash
docker exec redis-stack redis-cli MODULE LIST
```

### 3.3 application.yaml

```yaml
server:
  port: 8095

spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY:}
      chat:
        options:
          model: qwen-plus
          temperature: 0.3
      embedding:
        model: text-embedding-v3
        dimensions: 1024
        text-type: document

    vectorstore:
      redis:
        initialize-schema: true
        index-name: course13-simple-rag-index
        prefix: "course13:"
        dimensions: 1024
        hnsw:
          m: 16
          ef-construction: 200
          ef-runtime: 10

  data:
    redis:
      url: ${REDIS_URL:redis://localhost:6379}
      client-type: jedis
```

关键点：

- `dimensions: 1024` 必须与 `text-embedding-v3` 输出维度、Redis 索引维度三者一致；
- `initialize-schema: true` 会在启动时创建索引；
- `client-type: jedis` 不可省略。

---

## 4. 多格式文档解析

`DocumentParseUtil` 按扩展名选择 Reader：

```java
DocumentReader reader = switch (type) {
    case "md", "markdown" -> new MarkdownDocumentReader(
            resource, MarkdownDocumentReaderConfig.defaultConfig());
    case "pdf", "doc", "docx", "txt", "text" -> new TikaDocumentReader(resource);
    default -> throw new IllegalArgumentException("不支持的文件格式：" + filename);
};
```

- Markdown 按标题结构解析，保留文档层次；
- PDF / DOC / DOCX / TXT 交给 Tika；
- 这里传 `Resource`，不依赖 `File`，因此打成 jar 后仍能从 `classpath:docs` 读取。

示例目录：

```text
src/main/resources/docs/
├── spring-ai-interview.md      # Markdown
├── java21-interview.docx       # Word
├── vector-db-interview.pdf     # PDF
└── agent-interview.txt         # 纯文本
```

---

## 5. 分块与批量 Embedding

### 5.1 TokenTextSplitter

```java
TokenTextSplitter.builder()
        .withChunkSize(400)
        .withChunkOverlap(50)
        .withMinChunkSizeChars(100)
        .withMinChunkLengthToEmbed(10)
        .withMaxNumChunks(10_000)
        .withKeepSeparator(true)
        .build();
```

- `chunkSize` 控制单块最大 token 数；
- `chunkOverlap` 让相邻块保留上下文，避免答案正好被切断；
- `withKeepSeparator(true)` 保留段落分隔符，改善可读性。

### 5.2 为什么需要 BatchingStrategy

百炼 `text-embedding-v3` 单次请求最多接受 10 条文本。一篇文档分块后往往超过 10 条，
如果一次 `vectorStore.add(allChunks)`，Embedding 请求会因批量过大失败。

自定义策略强制每 10 条一批：

```java
@Bean
public BatchingStrategy embeddingBatchingStrategy() {
    return documents -> {
        List<List<Document>> batches = new ArrayList<>();
        for (int i = 0; i < documents.size(); i += 10) {
            batches.add(documents.subList(i, Math.min(i + 10, documents.size())));
        }
        return batches;
    };
}
```

`RedisVectorStore` 在执行 Embedding 前会使用容器中的 `BatchingStrategy`，因此不需要手工循环调用
EmbeddingModel。

---

## 6. 幂等入库

如果每次点击“加载文档”都直接 `add`，Redis 中会不断出现重复片段。本课程为每个片段生成稳定 ID：

```text
course13-{文件名的 MD5 前 8 位}-{块序号}
```

入库前先删除同一批 ID，再写入：

```java
vectorStore.delete(allIds);
vectorStore.add(allChunks);
```

效果：

- 同一份文档重复加载会覆盖旧片段；
- 不需要先清空整个 Redis 索引；
- 重启应用后 ID 仍然可复现。

> RedisVectorStore 默认只索引 `content` / `embedding`，自定义 metadata 未声明时不会随检索结果返回。
> 因此 `SimpleRagService` 还会根据片段 ID 回填文件名和块序号，保证前端引用不显示 `unknown`。

---

## 7. 检索与 RAG 问答

### 7.1 纯检索

```java
SearchRequest.builder()
        .query(query)
        .topK(4)
        .similarityThreshold(0.35)
        .build();
```

`topK` 控制召回数量，`similarityThreshold` 过滤低相关片段。阈值越高越严格，资料不足时会返回空列表。

### 7.2 QuestionAnswerAdvisor

```java
QuestionAnswerAdvisor advisor = QuestionAnswerAdvisor.builder(vectorStore)
        .searchRequest(SearchRequest.builder()
                .topK(topK)
                .similarityThreshold(threshold)
                .build())
        .build();

ChatClientResponse response = chatClient.prompt()
        .advisors(advisor)
        .user(question)
        .call()
        .chatClientResponse();
```

Advisor 做两件事：

1. 用用户问题检索 `VectorStore`；
2. 把命中片段拼进提示词，再交给聊天模型。

命中的片段可以从响应元数据中取出：

```java
response.chatResponse().getMetadata()
        .get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
```

本课程把它转换为 `references` 返回前端，实现答案可溯源。

---

## 8. 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/simple-rag/meta` | 模型、索引、最近一次入库状态 |
| POST | `/simple-rag/documents/ingest` | 解析并加载 `classpath:docs` |
| POST | `/simple-rag/retrieve` | 纯向量检索，不调用聊天模型 |
| POST | `/simple-rag/ask` | RAG 问答，返回答案和 references |
| GET | `/simple-rag/prompt` | 查看 RAG 系统提示词 |

请求示例：

```bash
curl -X POST http://localhost:8095/simple-rag/retrieve \
  -H 'Content-Type: application/json' \
  -d '{"query":"RAG 的完整流程是什么？","topK":4,"threshold":0.35}'

curl -X POST http://localhost:8095/simple-rag/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"Java 21 有哪些主要新特性？","topK":4,"threshold":0.35}'
```

---

## 9. 前端页面

页面：<http://localhost:5173/class13>

三段式布局：

1. **加载示例知识库**：显示文件类型、大小、切块数；
2. **向量检索**：调整 Top K / 阈值，查看每个片段的相似度；
3. **RAG 问答**：展示答案和命中片段，核对引用来源。

Vite 代理：`/api/class13` → `http://localhost:8095`。

---

## 10. 启动与验证

```bash
# 1. 启动 Redis Stack
docker run -d --name redis-stack -p 6379:6379 -p 8001:8001 redis/redis-stack:latest

# 2. 配置 Key
export AI_DASHSCOPE_API_KEY=sk-你的百炼APIKey

# 3. 构建
mvn -pl spring-ai2-alibaba-example-simple-rag -am -DskipTests package

# 4. 启动
mvn -pl spring-ai2-alibaba-example-simple-rag spring-boot:run
```

### 已验证内容

- 后端 Maven 打包通过；
- 前端 `vue-tsc --noEmit` 与 `vite build` 通过；
- Redis Stack 启动后自动创建 `course13-simple-rag-index`；
- 真实加载 4 个示例文件，共 **48 个片段**：
  - `agent-interview.txt` 11 块
  - `java21-interview.docx` 7 块
  - `spring-ai-interview.md` 20 块
  - `vector-db-interview.pdf` 10 块
- `/simple-rag/retrieve` 返回相关片段，最高相似度约 0.84；
- `/simple-rag/ask` 返回基于 Java 21 资料的答案和 4 条 references；
- 参数为空返回 400；Redis 不可用时返回 503；未配置 Key 时 DashScope 自动配置会在启动阶段直接失败，并提示检查 `spring.ai.dashscope.api-key`。

### 说明

真实入库与问答使用本地配置了 Key 的开发实例验证。Redis 未声明 metadata 时的来源回填逻辑
已加入并通过编译；重启后端后生效。

---

## 11. 常见问题

### 11.1 `unknown command 'FT.CREATE'`

使用的是普通 Redis，不是 Redis Stack。换成 `redis/redis-stack`，或安装 RediSearch 模块。

### 11.2 写入成功但检索不到

优先检查维度：

- `text-embedding-v3` 输出维度；
- `spring.ai.vectorstore.redis.dimensions`；
- 已有索引的实际维度。

三者必须一致。修改维度后需要删除旧索引重建。

### 11.3 报“单次最多 10 条文本”

确认 `BatchingStrategy` Bean 已生效，并且每批不超过 10 条。

### 11.4 引用来源显示 `unknown`

Redis 默认不索引自定义 metadata。本课程已用片段 ID 回填；若自行改造，需要给
`RedisVectorStore` 声明 `MetadataField`，或同样从 ID 恢复来源。

### 11.5 重复点击加载会不会重复写入

不会。片段 ID 稳定，入库前会先 `delete` 同一批 ID。

### 11.6 启动时报缺少 api-key

课程 13 的 `EmbeddingModel` 在启动阶段就要创建，因此必须先配置 Key：

```bash
export AI_DASHSCOPE_API_KEY=sk-你的百炼APIKey
```

没有 Key 时应用不会进入可服务状态，这不是运行期 503。

### 11.7 返回 401 / 403

检查：

- `AI_DASHSCOPE_API_KEY` 是否配置；
- Key 是否属于当前百炼地域；
- 是否开通 `qwen-plus` 与 `text-embedding-v3`。

### 11.8 Tika 报 `NoSuchMethodError: Parser$Builder.maxOpenBlockParsers`

这是 `commonmark` 版本冲突：

- `spring-ai-markdown-document-reader:2.1.0` 传递依赖 `commonmark 0.22.0`；
- Tika `4.0.0` 的 `MarkdownParser` 需要 `commonmark 0.30.0`。

Maven 默认选择路径更近的 `0.22.0`，运行时就会缺方法。本模块已显式声明：

```xml
<dependency>
    <groupId>org.commonmark</groupId>
    <artifactId>commonmark</artifactId>
    <version>0.30.0</version>
</dependency>
```

验证：

```bash
mvn -pl spring-ai2-alibaba-example-simple-rag dependency:tree \
  -Dincludes=org.commonmark:commonmark
# org.commonmark:commonmark:jar:0.30.0:compile
```

修复后 4 种格式均能解析，共 48 个片段。

---

## 12. 小结

Simple RAG 的关键不是“接一个大模型”，而是把资料处理链路做稳：

1. 选对 Reader，保留文档结构；
2. 合理分块，控制 chunk 大小与重叠；
3. 遵守 Embedding 接口的批量限制；
4. 用稳定 ID 保证可重复入库；
5. 用 `QuestionAnswerAdvisor` 把检索和生成串起来；
6. 返回 references，让答案可以核对。

这套结构可以直接扩展到课程 11 的 Milvus、生产环境的权限过滤，以及 Agentic RAG。
