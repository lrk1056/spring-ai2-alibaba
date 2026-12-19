# 课程11：Milvus 向量库与 RAG 学习笔记

## 1. 课程目标与知识点

本课把「向量」从单条文本相似度推进到真正的向量数据库：

- 用 **Milvus** 持久化文档、元数据与 embedding，理解 Collection / Schema / Index / Metric 的关系。
- 对 Collection 中的文档完成 **增、删、改、查**，并区分两类 API：
  - `VectorStore`：负责写入、删除、相似度检索；
  - `MilvusServiceClient`：负责按主键查询、全量浏览、统计、原生 `upsert`。
- 用 **ChatClient + 系统提示词 + QuestionAnswerAdvisor** 实现基础 RAG 问答。
- 理解 RAG 的边界：检索质量决定回答质量，资料没覆盖时必须允许模型说「不知道」。

## 2. 运行环境与依赖

### 2.1 环境要求

| 组件 | 要求 |
|---|---|
| JDK | 21 |
| Spring Boot | 4.2.0 |
| Spring AI | 2.1.0 |
| Spring AI Alibaba | 2.1.0.1 |
| Milvus | standalone，默认 `localhost:19530` |
| DashScope | 环境变量 `AI_DASHSCOPE_API_KEY` |

本机联调时 Milvus 由 etcd + MinIO + milvus-standalone 三个容器组成，启动后 `19530` 可连接、`9091/healthz` 返回健康即可。

### 2.2 Maven 依赖

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-milvus-store</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-autoconfigure-vector-store-milvus</artifactId>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-vector-store-advisor</artifactId>
</dependency>
```

> **坐标变更（踩坑）**：很多 1.0.x 教程写的是 `spring-ai-advisors-vector-store`。
> 在 Spring AI **2.1.0** 中该坐标在 Maven 中央仓库返回 404，`QuestionAnswerAdvisor` 位于
> `spring-ai-vector-store-advisor`。依赖写错时表现为「本地仓库找不到 / 编译期缺类」，
> 不是运行期问题。

## 3. YAML 配置

```yaml
spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}
      embedding:
        model: text-embedding-v3
        dimensions: 1024
        text-type: document

    vectorstore:
      type: milvus
      milvus:
        initialize-schema: true
        client:
          host: ${MILVUS_HOST:localhost}
          port: ${MILVUS_PORT:19530}
        database-name: default
        collection-name: course_docs
        embedding-dimension: 1024
        index-type: IVF_FLAT
        metric-type: COSINE
        index-parameters: '{"nlist":128}'

server:
  port: 8093
```

关键点：

1. **维度必须三处一致**：`embedding-dimension`、DashScope `dimensions`、集合实际 Schema。
   维度不一致时，写入可能直接报错，或写入成功但检索永远召回不到。
2. `initialize-schema: true`：启动阶段自动创建 Collection、索引并 load；**不会创建 database**，
   自定义 database 必须提前建好，否则启动直接报 `database not found`。
   生产环境通常由 DBA 预建，应用只负责读写。
3. `metric-type: COSINE`：文本 embedding 常用余弦相似度；`L2` / `IP` 的分数语义不同，
   不要拿不同度量的分数直接比较。
4. **不要配置空的 username/password**。自动配置对空字符串也会调用
   `ConnectParam.withAuthorization`，SDK 抛出 `Username cannot be null or blank`，应用启动失败。
   未开鉴权时直接省略这两个键。

### 3.1 Collection Schema

`MilvusVectorStore` 自动建表时使用如下结构：

| 字段 | 类型 | 说明 |
|---|---|---|
| `doc_id` | VARCHAR(36) | 主键，Spring AI `Document#id`，默认 UUID |
| `content` | VARCHAR(65535) | 文档正文 |
| `metadata` | JSON | 业务元数据，如 category / source / tags / createdAt |
| `embedding` | FLOAT_VECTOR(1024) | 向量字段 |

因此自定义文档 ID 必须满足「1～36 位字母、数字、下划线、短横线」，否则插入会失败。

## 4. 文档 CRUD 的实现

### 4.1 为什么不能只用 VectorStore

`VectorStore` 的接口只有 `add`、`delete`、`similaritySearch` 等能力：

- 没有「按 ID 查询单条文档」；
- 没有「列出集合内全部文档」；
- 2.1.0 的 `MilvusVectorStore` **没有实现** `upsert`，调用默认实现会抛
  `UnsupportedOperationException`。

所以本课把职责拆开：

```text
写入 / 删除 / 向量检索  →  VectorStore
按 ID 查询 / 列表 / 统计 / upsert  →  MilvusServiceClient（Milvus 原生 SDK）
```

### 4.2 增

```java
vectorStore.add(List.of(
        Document.builder()
                .id(id)
                .text(content)
                .metadata(metadata)
                .build()));
```

- `id` 省略时生成 UUID；
- `metadata` 由业务字段组成，额外补 `createdAt`；
- 写入前用 `getOrNull(id)` 判重，避免同 ID 覆盖语义不明确。

### 4.3 查

按主键查询用 Milvus 原生 `query`：

```java
QueryParam param = QueryParam.newBuilder()
        .withDatabaseName(database)
        .withCollectionName(collection)
        .withConsistencyLevel(ConsistencyLevelEnum.STRONG)
        .withExpr("doc_id == \"" + id + "\"")
        .withOutFields(List.of("doc_id", "content", "metadata"))
        .withLimit(1L)
        .build();
```

两个细节：

- **一致性级别选 STRONG**：写完立刻查、删完立刻验证，避免 Bounded 一致性下的短暂不可见。
- **ID 必须先校验**：表达式是字符串拼接，直接拼用户输入会带来表达式注入风险。
  本课用正则限制字符集与长度，再拼进 `==`。

列表查询用 `doc_id != ""` 取回全部文档。Milvus 的 `query` **不支持 ORDER BY**，
所以本课在应用侧按 `metadata.createdAt` 倒序，再分页返回；一次最多取 1000 条，课程演示足够。

### 4.4 改：为什么用原生 upsert

最直觉的做法是「先 delete 再 add」：

```text
delete(id) → add(同 id 新内容)
```

问题：

1. 要对新内容重新生成一次 embedding，多一次模型调用；
2. 删除与写入之间存在短暂空窗，并发查询可能看不到文档；
3. 某些版本/一致性组合下，同主键重复写入的可见性容易踩坑。

Milvus 原生 `upsert` 是原子语义，且一条记录的所有字段都要重新给出：

```java
float[] embedding = embeddingModel.embed(content);

List<InsertParam.Field> fields = List.of(
        new InsertParam.Field("doc_id", List.of(id)),
        new InsertParam.Field("content", List.of(content)),
        new InsertParam.Field("metadata", List.of(metadataJson)),
        new InsertParam.Field("embedding", List.of(EmbeddingUtils.toList(embedding)))
);

milvusClient.upsert(UpsertParam.newBuilder()
        .withDatabaseName(database)
        .withCollectionName(collection)
        .withFields(fields)
        .build());
```

`metadata` 是 JSON 字段，写入时用 Gson 转成 `JsonObject`；查询回来再转回 `Map`。

### 4.5 删

- 单条删除：先 `get(id)` 确认存在，再 `vectorStore.delete(List.of(id))`，
  随后用 STRONG 查询确认已不可见。
- 清空集合：先查出全部 ID，再分批 `delete`。保留集合与索引结构，
  下次写入不需要重新建表。

### 4.6 Collection 的建表与删表

文档接口只操作「表里的数据」，建表 / 删表由 `MilvusCollectionService` 负责：

| 方法 | 路径 | 行为 |
|---|---|---|
| GET | `/milvus/collection/schema` | `describeCollection` + `describeIndex` + `getLoadState` |
| POST | `/milvus/collection` | `createCollection` → `createIndex` → `loadCollection` |
| DELETE | `/milvus/collection` | `release` → `dropIndex` → `dropCollection` |

建表 Schema 与 `MilvusVectorStore` 完全一致，避免「自己建的表 Spring AI 不认」：

```java
CollectionSchemaParam schema = CollectionSchemaParam.newBuilder()
        .addFieldType(FieldType.newBuilder().withName("doc_id")
                .withDataType(DataType.VarChar).withMaxLength(36)
                .withPrimaryKey(true).withAutoID(false).build())
        .addFieldType(FieldType.newBuilder().withName("embedding")
                .withDataType(DataType.FloatVector).withDimension(1024).build())
        .build();
```

几个实现细节：

1. 集合名固定取配置 `spring.ai.vectorstore.milvus.collection-name`，避免建出文档接口不会使用的孤立集合。
2. 索引参数按类型区分：IVF 用 `nlist`，HNSW 用 `M` / `efConstruction`；建索引时 `withSyncMode(true)` 等待索引可用。
3. 建完索引必须 `loadCollection`，否则检索会报集合未加载。
4. 删除集合会同时删除数据、索引与 Schema，重建后需要重新写入文档。
5. `initialize-schema` 只建集合，不建 database；自定义 database 必须提前存在。

## 5. 相似度检索

```java
SearchRequest request = SearchRequest.builder()
        .query(question)
        .topK(4)
        .similarityThreshold(0.35)
        .build();

List<Document> docs = vectorStore.similaritySearch(request);
```

- `topK`：最多返回几条片段；
- `similarityThreshold`：低于阈值的直接丢弃，避免把无关内容塞给模型；
- 返回的 `Document#getScore()` 是本条片段与问题的相似度，前端可以展示，便于调参。

这一步**不调用大模型**，是纯向量召回。排查 RAG 问题时，先确认这一步能否召回正确片段，
再去看提示词与模型。

## 6. RAG 问答

### 6.1 装配

```java
@Bean
public ChatClient ragChatClient(DashScopeChatModel chatModel, VectorStore vectorStore) {
    QuestionAnswerAdvisor advisor = QuestionAnswerAdvisor.builder(vectorStore)
            .searchRequest(SearchRequest.builder()
                    .topK(4)
                    .similarityThreshold(0.35)
                    .build())
            .build();

    return ChatClient.builder(chatModel)
            .defaultSystem(SYSTEM_PROMPT)
            .defaultAdvisors(advisor)
            .build();
}
```

一次请求的链路：

```text
用户问题
  → QuestionAnswerAdvisor.before()
      用问题做 embedding → Milvus 相似度检索 topK 片段
      把片段拼进提示词
  → DashScope 模型生成
  → 返回答案（context 中同时带有 qa_retrieved_documents）
```

### 6.2 系统提示词

```text
你是「Spring AI + Milvus 课程资料」问答助手……
1. 只依据【参考资料】回答，不要使用资料之外的知识补充事实。
2. 如果参考资料没有覆盖问题，直接说“知识库中没有相关资料”……
3. 先给一句结论，再用 2-4 条要点解释；引用资料时标注序号。
4. 用中文回答，术语保留英文原名。
5. 与课程资料无关的问题，简短说明助手职责。
```

系统提示词负责「行为边界」，Advisor 负责「注入资料」，两者缺一不可：

- 只有 Advisor：模型可能拿片段自由发挥，资料不足也硬答；
- 只有系统提示词：模型根本看不到私有资料，只能泛泛而谈。

### 6.3 同步接口返回参考资料

`ChatClient.call().chatClientResponse()` 可以拿到 Advisor 写入的上下文：

```java
Object retrieved = response.chatResponse().getMetadata()
        .get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
```

把它转成 `List<DocumentView>` 一起返回，前端就能展示「这次答案依据了哪几段资料」，
便于验证 RAG 是否真的生效，而不是模型在背答案。

流式接口只返回文本增量；前端在发问前先调用一次 `/milvus/search` 展示命中资料。

## 7. 接口一览

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/milvus/stats` | 集合名、维度、索引、文档数 |
| GET | `/milvus/collection/schema` | 查看 Schema、索引、load 状态 |
| POST | `/milvus/collection` | 显式建表（Schema + 索引 + load） |
| DELETE | `/milvus/collection` | 删表（数据与索引一并删除） |
| POST | `/milvus/documents` | 新增文档 |
| GET | `/milvus/documents?limit&offset` | 文档列表（createdAt 倒序） |
| GET | `/milvus/documents/{id}` | 按 ID 查询 |
| PUT | `/milvus/documents/{id}` | 修改（原生 upsert） |
| DELETE | `/milvus/documents/{id}` | 删除单条 |
| DELETE | `/milvus/documents` | 清空集合内文档 |
| POST | `/milvus/documents/seed` | 预置 4 条课程演示数据（幂等） |
| GET | `/milvus/search?query&topK&threshold` | 相似度检索 |
| GET | `/milvus/rag/prompt` | 查看系统提示词 |
| GET | `/milvus/rag/chat?question` | 同步 RAG，返回答案 + 参考资料 |
| GET | `/milvus/rag/chat/stream?question` | SSE 流式 RAG |

推荐验证顺序：

1. `GET /milvus/collection/schema`：确认字段、索引、load 状态；
2. `GET /milvus/stats`：确认集合存在、维度 1024；
2. `POST /milvus/documents/seed`：写入演示数据；
3. `GET /milvus/documents`：确认列表与元数据；
4. `GET /milvus/search?query=Milvus 集合字段&topK=4&threshold=0.3`：确认能召回；
5. `GET /milvus/rag/chat?question=RAG 的流程是什么`：确认答案引用了资料；
6. `PUT /milvus/documents/seed-rag`：修改后重新检索，确认新内容生效；
7. `DELETE /milvus/documents/seed-rag`：删除后确认查不到。

## 8. 前端页面

路由 `/class11`，页面 `src/views/MilvusView.vue`，包含四块：

1. **集合概览**：collection、文档数、维度、索引/度量，支持刷新、预置数据、清空。
2. **文档 CRUD**：左侧表单新增/修改，右侧分页列表，支持编辑与删除。
3. **相似度检索**：问题 + topK + threshold，展示排名、分数与元数据。
4. **RAG 问答**：展示命中的参考资料、流式答案，并可查看系统提示词。

代理配置：

```text
.env.development  VITE_API_MILVUS=/api/class11
vite.config.ts    '/api/class11' -> http://localhost:8093
```

## 9. 常见问题与踩坑记录

### 9.1 启动报 `Username cannot be null or blank`

**现象**：应用启动阶段创建 `MilvusServiceClient` 失败。
**根因**：YAML 里写了 `username: ${MILVUS_USERNAME:}`，空字符串仍被自动配置传给
`withAuthorization`。
**修复**：未开鉴权时不写 username/password。
**验证**：应用正常启动，`/milvus/stats` 返回集合信息。

### 9.2 写入成功但检索不到

按顺序排查：

1. `embedding-dimension` 与 `text-embedding-v3` 的 `dimensions` 是否都是 1024；
2. 集合是否已 load（`initialize-schema: true` 会自动 load）；
3. 检索阈值是否过高（先降到 0，看是否有结果）；
4. `metric-type` 是否与建索引时一致，修改配置不会自动重建已有集合。

### 9.3 `VectorStore#upsert` 抛 `UnsupportedOperationException`

**根因**：2.1.0 的 `MilvusVectorStore` 未实现 upsert。
**修复**：修改走 `MilvusServiceClient.upsert`，或 delete + add（不推荐，见 4.4）。

### 9.4 列表顺序不稳定

Milvus `query` 不保证顺序，`offset/limit` 直接分页可能重复或漏数据。
本课先取回最多 1000 条，在应用侧按 `createdAt` 排序后再分页；数据量大时应改用
基于游标（last id / last createdAt）的分页。

### 9.5 文档 ID 超长或含特殊字符

`doc_id` 是 `VARCHAR(36)`，且本课要拼接表达式。统一限制为
`[A-Za-z0-9_-]{1,36}`，由服务层校验并返回 400。

### 9.6 RAG 答非所问

- 先看 `/milvus/search` 是否召回正确片段；
- 再看片段是否被截断（`content` 上限 65535，但过长会稀释语义）；
- 最后调系统提示词与阈值。不要一上来就改模型。

### 9.7 启动报 `database not found`

**现象**：`MilvusServiceClient` 创建失败，日志提示 `database not found[database=demo_db]`。
**根因**：`spring.ai.vectorstore.milvus.database-name` 指向了不存在的数据库；
`initialize-schema` 只建集合，不会建库。
**修复**：改用 `default`，或先在 Milvus 中创建该 database。
**验证**：应用启动成功，`/milvus/collection/schema` 返回 `exists=true`。

## 10. 本课小结

- Milvus 把「向量 + 标量元数据」放在同一个 Collection 里，检索与业务过滤可以共存。
- `VectorStore` 是跨向量库的抽象，但不是万能 CRUD；按 ID 查询、列表、upsert 要回到原生 SDK。
- 修改优先用原生 `upsert`，避免 delete + add 的空窗与重复向量化。
- RAG 的效果由「召回质量 + 提示词边界」共同决定；系统提示词必须允许模型说「资料中没有」。
- 先用检索接口验证召回，再用问答接口验证生成，是排查 RAG 问题最省时间的顺序。

## 11. 交付检查

- [x] 模块 `spring-ai2-alibaba-example-milvus`，端口 8093，包路径 `com.lrk`。
- [x] Milvus 依赖与 YAML 配置，`initialize-schema` 自动建集合与索引。
- [x] Collection 管理：查看 Schema、显式建表（Schema + 索引 + load）、删表。
- [x] 文档增删改查、列表分页、统计、预置数据、清空。
- [x] 相似度检索与分数展示。
- [x] ChatClient + 系统提示词 + QuestionAnswerAdvisor 的同步/流式 RAG。
- [x] 前端 `/class11` 页面、代理、环境变量与导航。
- [x] `api.http` 覆盖全部接口。
- [x] 本课程文档与 `doc/README.md` 索引。
- [ ] 嵌入与 RAG 实际调用：需配置有效的 `AI_DASHSCOPE_API_KEY` 后按第 7 节顺序复测。
