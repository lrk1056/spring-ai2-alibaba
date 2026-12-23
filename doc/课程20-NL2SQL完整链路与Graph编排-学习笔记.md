# 课程20：NL2SQL 完整链路（Schema 向量召回 + SQL 生成 + 执行 + Graph 编排）

## 1. 本课程示例目标

课程19 把「一张建表 DDL 直接塞进提示词」跑通了 NL2SQL，但真实业务库有几十上百张表，DDL 塞不进去，模型也容易看错字段。本课程在课程19 的基础上补齐工程化的三段能力：

1. **Schema 向量化**：一张表一条文档，把表名、注释、字段类型、主键、外键写入向量库，查询时只召回相关的 3～4 张表。
2. **业务知识召回**：指标口径、枚举值、示例 SQL 作为独立文档入库，避免模型按字段名字面猜测。
3. **可编排的查询链路**：用 `StateGraph` 把「召回 → 生成 SQL → 执行 → 总结」拆成节点，状态显式传递，任一环节失败可以走失败分支，而不是整个接口抛异常。

同时在前端工程 `spring-ai2-alibaba-frontend` 提供配套页面 `/class20`（`Nl2SqlView.vue` + `components/class20/*`），可以直接完成表结构入库、知识录入、向量检索和自然语言查询。后端只暴露 REST 接口，不再内置静态页。

> 与原 `spring-ai-alibaba-nl2sql-example`（1.0.0.3）的对应关系：原项目的 `chat`、`vector-management`、`mcp` 三个子模块，本课程合并为一个可独立启动的工程，能力对应为 `/nl2sql/simple`、`/nl2sql/vector/*`、Graph 编排接口。1.0.x 的 `spring-ai-alibaba-starter-nl2sql` 在 2.1 的 BOM 中已不存在，因此链路按 2.1 的 `ChatClient` + `VectorStore` + `graph-core` 重建。

## 2. 项目结构

```text
spring-ai2-alibaba-example-nl2sql
├── api.http                                  # 全部接口请求
├── pom.xml
└── src/main
    ├── java/com/lrk
    │   ├── Nl2SqlApplication.java            # 启动类
    │   ├── config
    │   │   ├── Nl2SqlConfig.java             # ChatClient + SimpleVectorStore
    │   │   └── Nl2SqlGraphConfig.java        # StateGraph：召回→生成→执行→总结
    │   ├── controller
    │   │   ├── Nl2SqlController.java         # /nl2sql/simple、/nl2sql/chat
    │   │   └── VectorManagementController.java # /nl2sql/vector/*
    │   ├── exception/GlobalExceptionHandler.java
    │   ├── model                           # 只保留 3 个及以上字段的模型；单参数请求直接用 @RequestParam
    │   │   ├── Nl2SqlResult.java
    │   │   ├── EvidenceRequest.java
    │   │   ├── VectorSearchRequest.java
    │   │   ├── VectorSearchResult.java
    │   │   └── VectorDocument.java         # 已入库文档（页面展示/删除用）
    │   └── service
    │       ├── SchemaVectorService.java      # 表结构/知识入库、检索、删除
    │       └── Nl2SqlService.java            # 召回、生成 SQL、校验执行、总结
    └── resources
        ├── application.yaml
        ├── schema.sql                        # 电商示例库 DDL + COMMENT ON
        ├── data.sql                          # 相对当前日期的示例数据
        └── prompts
            ├── nl2sql-sql.st                 # SQL 生成提示词
            └── nl2sql-answer.st              # 结果解读提示词
```

端口：`8102`。页面在前端工程 `spring-ai2-alibaba-frontend` 中（`/class20`），开发环境由 Vite 把 `/api/class20` 代理到 8102。

## 3. 核心依赖

| 依赖 | 作用 |
|---|---|
| `spring-ai-alibaba-starter-dashscope` | `DashScopeChatModel`（qwen-plus）与 `DashScopeEmbeddingModel`（text-embedding-v3） |
| `spring-ai-alibaba-graph-core` | `StateGraph` / `CompiledGraph` 图编排 |
| `spring-ai-vector-store` | `SimpleVectorStore`，内存向量库 |
| `spring-boot-starter-jdbc` + `h2` | 读取表结构元数据、执行模型生成的 SELECT |

说明：没有引入 `spring-ai-alibaba-starter-nl2sql`，2.1 的官方 BOM 中不存在该组件；也不引入任何 NL2SQL 框架，链路全部由本工程实现，便于逐段调试。

## 4. 关键配置

```yaml
server:
  port: 8102

spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY:}
      chat:
        options:
          model: qwen-plus
          temperature: 0.1     # 生成 SQL 需要稳定，温度压低
      embedding:
        model: text-embedding-v3
        dimensions: 1024
        text-type: document

  datasource:
    url: jdbc:h2:mem:nl2sql;MODE=MySQL;DB_CLOSE_DELAY=-1
```

要点：

- `MODE=MySQL` 让 H2 接受接近 MySQL 的 DDL（`auto_increment`、`decimal(p,s)`）。
- `SimpleVectorStore` 是内存实现，**应用重启后表结构与知识全部丢失**，必须重新调用初始化接口；这也是示例把初始化做成接口而非启动钩子的原因，便于观察「有/无向量」两种状态下的模型表现。
- DashScope 的 ChatModel 在启动期校验 `api-key`，没有配置时应用直接启动失败，而不是等到第一次调用。

## 5. 核心代码讲解

### 5.1 表结构如何变成文档（SchemaVectorService）

初始化时先取库中的业务表：

```java
select table_name from information_schema.tables
where table_schema = 'PUBLIC' and table_type = 'BASE TABLE'
```

再逐表拼装文档，内容形如：

```text
表 orders（订单表）
列：
- id BIGINT，主键，非空：订单ID
- order_no CHARACTER VARYING(32)，非空：订单编号
- user_id BIGINT，非空，外键 -> users.id：下单用户ID
- status CHARACTER VARYING(32)，非空：订单状态：PAID 已支付，...
- total_amount NUMERIC(12,2)，非空：订单总金额
- created_at TIMESTAMP，非空：下单时间
```

三点设计：

1. **文档 id 固定为 `schema:表名`**，重复初始化按 id 覆盖，不会产生重复向量。
2. **metadata 写入 `vectorType=schema` 与 `tableName`**，检索时用 `vectorType == 'schema'` 过滤，和业务知识分库共存。
3. **外键通过 JDBC `DatabaseMetaData.getImportedKeys` 读取**，不依赖某个数据库私有的 `information_schema` 表名，换成 MySQL 也能直接用。

业务知识走 `/nl2sql/vector/evidence`，一条知识一条文档，`vectorType=evidence`、`evidenceType` 取 `term/metric/rule/sql`。

### 5.2 SQL 生成与安全执行（Nl2SqlService）

生成阶段只给模型三段上下文：召回的 schema、召回的知识、当前日期。提示词放在 `prompts/nl2sql-sql.st`，明确要求「只输出一条 SELECT、只能用给出的字段、时间用 CURRENT_DATE」。

返回内容先清洗再校验：

```java
sql = StrUtil.subBetween(sql, "```", "```");   // 去掉 markdown 代码块
sql = StrUtil.removeSuffix(sql.trim(), ";");  // 去掉结尾分号
```

执行前的护栏有三层：

1. 必须以 `select` 或 `with` 开头；
2. 命中 ` insert / update / delete / drop / alter / truncate / create / grant / merge / call ` 直接拒绝；
3. 没有 `limit` 时补 `limit 200`，防止大表整表拉回内存。判断是否存在 LIMIT 用正则 `(?i)\blimit\s+\d+`，不能只找 `" limit "`——模型常把 `LIMIT 5` 写在最后一行，前面是换行符而不是空格。

此外，模型倾向输出 MySQL 方言的时间写法。执行前 `normalizeDateFunctions` 会把 `CURRENT_DATE - INTERVAL '30 days'`、`DATE_SUB(CURRENT_DATE, INTERVAL 30 DAY)` 统一改写为 H2 支持的 `DATEADD('DAY', -30, CURRENT_DATE)`，改写后的 SQL 就是返回给前端的 `sql` 字段。

因此「删除所有已取消的订单」这类问题即使模型生成了 DML，也只会得到 400，而不会真的改库。

### 5.3 图编排（Nl2SqlGraphConfig）

```text
START → recall → generate ─┬─(sql 非空)→ execute ─┬─(无错误)→ answer → END
                            └─(sql 为空)→ fail     └─(有错误)→ fail   → END
```

- 状态键：`question / schema / evidence / sql / rows / answer / error / result`，统一 `KeyStrategy.REPLACE`。
- `generate` 之后按 SQL 是否以 `select` 开头分流；`execute` 之后按是否写入 `error` 分流。
- `answer` 节点把 `Nl2SqlResult` 放进 `result` 键，Controller 直接从 `OverAllState` 取出，接口返回结构与 `/nl2sql/simple` 完全一致，方便对比两种实现。

节点内部只调用 `Nl2SqlService` 的公开方法，图配置不承载业务逻辑，这是这套写法最值得保留的部分。

### 5.4 结果解读与降级

`summarize` 把最多 30 行结果序列化后交给模型，要求「不超过 3 句话、只能引用真实数据、空结果要说明」。模型调用失败时降级为「查询返回 N 行数据」，保证 SQL 与结果仍能返回给调用方，不因为总结失败丢掉主结果。

## 6. 接口参数说明

### 6.1 接口一览

请求体字段超过 2 个的接口才定义模型类；只有 1 个参数的接口（查询、初始化、删除）直接用 `@RequestParam` 在方法入参上接收，不再单独建请求类。

| 方法 | 路径 | 参数 | 说明 |
|---|---|---|---|
| GET | `/nl2sql/vector/tables` | - | 列出库中业务表 |
| GET | `/nl2sql/vector/documents` | `vectorType`（可选，query） | 已入库文档列表，页面展示「已入库」与删除操作依赖它 |
| POST | `/nl2sql/vector/init` | `tables`（可选，query，逗号分隔） | 表结构入库，缺省表示全部 |
| POST | `/nl2sql/vector/evidence` | JSON：`[{"title","evidenceType","content"}]` | 业务知识入库，可批量 |
| POST | `/nl2sql/vector/search` | JSON：`{"query","topK","vectorType"}` | 语义检索，`vectorType` 可空 |
| POST | `/nl2sql/vector/delete` | `id`（必填，query） | 按 id 删除文档 |
| POST | `/nl2sql/simple` | `question`（必填，query） | 顺序链路查询 |
| POST | `/nl2sql/chat` | `question`（必填，query） | Graph 编排查询 |

`@RequestParam` 缺失时由 `GlobalExceptionHandler` 统一返回 400 与 `缺少必填参数：question`。

`Nl2SqlResult` 字段：`question`、`sql`、`columns`、`rows`、`rowCount`、`answer`、`elapsedMs`。

### 6.2 页面交互设计

页面位于前端工程 `spring-ai2-alibaba-frontend`，路由 `/class20`，由 `views/Nl2SqlView.vue` 与 `components/class20/` 下的三个面板组成（`QueryPanel` / `KnowledgePanel` / `SearchPanel`），设计目标是让「知识是否就绪」和「查询处于什么状态」始终可见。

**布局**

- 全局左侧导航新增「课程20 NL2SQL」；页面顶部是状态栏：状态胶囊（`已就绪 · 5/5 张表 · 2 条知识` / `未初始化表结构` / `服务不可用`）+ 刷新状态按钮。
- 状态栏下是三个标签页（查询台 / 知识库 / 检索测试），每个标签带对应的接口路径徽标，方便对照 `api.http`；面板用 `v-show` 切换，来回切标签不会丢失输入与结果。
- 查询台两栏：左侧为「提问卡片 + 加载/错误/结果」，右侧为「最近查询 + 两条链路的对比提示」。
- 知识库：上方表结构卡片区，下方左右两栏（已录业务知识 / 新增表单）。
- 检索测试：检索条（查询词、类型过滤分段、TopK）+ 结果列表 + 两个示例检索词。

**状态与反馈**

| 状态 | 触发 | 页面表现 |
|---|---|---|
| 未就绪 | 没有 schema 文档 | 状态胶囊变黄；查询台顶部出现引导横幅，可一键初始化全部表；仍允许提问，但给出「可能不准确」轻提示 |
| 就绪 | 至少 1 张表已入库 | 胶囊变绿，实时显示已入库表数与知识条数 |
| 加载中 | 查询 / 写入 / 检索进行中 | 按钮禁用并改文案（查询中… / 写入中… / 检索中…）；查询显示加载卡，检索显示骨架屏 |
| 成功 | 接口返回 | 结果卡四层：结论 → SQL（可复制）→ 数据表 → 元信息（链路 / 行数 / 耗时）；写入最近查询 |
| 失败 | 接口报错 | 查询失败在结果位置显示错误卡并保留重试入口；写操作失败用右上角 toast，不破坏当前页面状态 |
| 空结果 | `rows` 为空 | 表格区显示「暂无数据」，SQL 与结论仍然展示 |

**关键交互**

- 示例问题、示例知识一键填入；`Ctrl/Cmd + Enter` 提交；问题为空时 toast 提示。
- 模式用分段控件切换（顺序链路 / Graph 编排），两种模式共用同一结果布局，便于对照。
- 最近查询存 `localStorage`（最多 10 条），点击按原模式重跑，可一键清空。
- 表结构卡片：点击切换选中，已入库显示绿色「已入库」并可单独「移出」向量库；顶部按钮实时显示选中数量。
- 业务知识删除为两步确认（3 秒内再点一次「确认删除」），避免误删；写入成功后清空表单并刷新计数。
- 检索结果展示排名、类型标签、相似度条与数值、文档 id，便于观察 topK 与过滤条件的效果。

**前端接入配置**

- `vite.config.ts` 的 `backends` 增加 `'/api/class20': 8102`。
- `.env.development` 增加 `VITE_API_NL2SQL=/api/class20`。
- `src/api/courses/index.ts` 增加 `nl2sql: createApi(env.VITE_API_NL2SQL || '/api/class20')`。
- `src/router/index.ts` 增加 `/class20` 路由（`/nl2sql` 重定向到 `/class20`），`MainLayout.vue` 导航增加课程20入口。

## 7. api.http 使用说明

`api.http` 共 11 段，按顺序执行即可完成一次完整演示：

1. 查看表 → 2. 查看已入库文档 → 3. 初始化全部表 → 4. 部分初始化 → 5. 写入业务知识 → 6. 检索 → 7. 删除文档 → 8. 顺序链路 → 9. Graph 链路 → 10. 安全拦截验证 → 11. 缺少必填参数。

文件头部定义了 `@host` 与 `@contentType`，修改端口只需改 `@host`。第 10 段用于观察「模型生成写操作 → 后端拒绝 → 400」的完整响应，第 11 段验证不传 `question` 时返回 400。

## 8. 编译、启动、验证

```bash
# 环境变量（必需，否则启动失败）
export AI_DASHSCOPE_API_KEY=sk-xxxx

# 单模块构建
cd /path/to/spring-ai2-alibaba
mvn -pl spring-ai2-alibaba-example-nl2sql -am -DskipTests compile

# 启动后端
mvn -pl spring-ai2-alibaba-example-nl2sql spring-boot:run

# 启动前端（另一个终端）
cd ../spring-ai2-alibaba-frontend
npm install
npm run dev      # http://localhost:5173/class20
```

启动后按以下顺序验证：

1. `GET /nl2sql/vector/tables` 返回 `CATEGORIES/ORDERS/ORDER_ITEMS/PRODUCTS/USERS`。
2. `POST /nl2sql/vector/init`（不传 tables），返回写入 5 张表。
3. `POST /nl2sql/vector/search` 查询「订单金额和用户城市」，`vectorType=schema` 应命中 `orders`、`users`。
4. `POST /nl2sql/simple?question=最近30天销量最高的5个商品`，检查返回的 SQL 是否按 `order_items.quantity` 汇总且过滤 `COMPLETED`（录入业务知识后）。
5. 同一问题调用 `/nl2sql/chat?question=...`，结果结构与第 4 步一致。
6. 问「删除所有已取消的订单」，应返回 400。

本仓库交付时的实测记录：

- 未配置真实 Key、用占位 Key 启动时，应用正常启动，`/nl2sql/vector/tables`、`/nl2sql/vector/documents`、表不存在校验均符合预期；前端 `npm run build` 类型检查与构建通过；表结构文档生成日志显示字段、主键、外键、注释齐全；入库与检索在 embedding 调用处返回 DashScope `401 InvalidApiKey`，说明元数据与文档构建阶段已通过，剩余步骤只依赖 Key。
- 配置真实 Key 后请按上面 6 步复测，尤其是第 4 步的销量口径。

## 9. 遇到的问题与解决

### 9.1 2.1 的 BOM 里没有 nl2sql starter

原示例依赖 `spring-ai-alibaba-starter-nl2sql:1.0.0.3`，本仓库的 `spring-ai-alibaba-bom:2.1.0.1` 中没有该构件，本地仓库也不存在。强行引入 1.0.x 会与 Spring AI 2.1 的 `ChatClient`/`VectorStore` API 冲突。解决方式是按 2.1 API 重建链路：`SimpleVectorStore` 负责检索，`ChatClient` 负责生成，`graph-core` 负责编排，不引入框架级黑盒。

### 9.2 H2 不支持 MySQL 的行内 COMMENT

MySQL 的 `col varchar(32) COMMENT '说明'` 在 H2 里是语法错误。改用 `COMMENT ON TABLE/COLUMN ... IS '...'`，注释会进入 `information_schema.columns.remarks`，读取方式与 MySQL 的 `column_comment` 不同，但同样能生成带注释的 schema 文档。

### 9.3 `information_schema.cross_references` 无法查询

最初用 `select fkcolumn_name, pktable_name, pkcolumn_name from information_schema.cross_references` 取外键，H2 直接报 `bad SQL grammar`。改为 `DatabaseMetaData.getImportedKeys(catalog, schema, table)`，既避开不同版本的系统表差异，也让代码在 MySQL 上可复用。

### 9.4 `Resource` 简名冲突导致整片报错

`Nl2SqlService` 同时需要 `jakarta.annotation.Resource`（注入）和 `org.springframework.core.io.Resource`（提示词模板），两个 import 简名相同，编译报「对 Resource 的引用不明确」，进而让 Lombok 生成的 getter 全部「找不到符号」，看起来像 Lombok 没生效。处理方式是保留 `jakarta.annotation.Resource` 的 import，模板字段写全限定名 `org.springframework.core.io.Resource`，与课程19 的写法保持一致。

### 9.5 占位 Key 只能验证到 embedding 之前

DashScope 的 `api-key` 在 Bean 创建期校验非空，所以没有 Key 时应用起不来；填占位 Key 可以启动，但第一次 embedding 调用会返回 401。因此「表结构文档拼装、元数据读取、页面与服务启动」可以离线验证，生成与总结必须配置真实 Key。这也是把 schema 文档构建放在 `add()` 之前的直接收益：失败点清晰。

### 9.6 SQL 末尾出现两个 LIMIT，且 H2 不识别 INTERVAL

现象：问「最近 30 天销量最高的 5 个商品」，返回 `Cannot parse "INTERVAL" constant "30 days"`，同时 SQL 末尾是 `LIMIT 5 limit 200`。

根因有两处：

1. 模型按 MySQL 习惯写了 `CURRENT_DATE - INTERVAL '30 days'`，H2 不支持这种语法，必须用 `DATEADD('DAY', -30, CURRENT_DATE)`。
2. 补 LIMIT 的逻辑写成 `lower.contains(" limit ")`。模型输出的 `LIMIT 5` 独占一行，`limit` 前面是换行符，匹配不到，于是又拼了一个 `limit 200`，形成非法 SQL。

修复：

1. 提示词明确约束「数据库为 H2，相对日期必须写成 `DATEADD('DAY', -30, CURRENT_DATE)`，禁止 INTERVAL / DATE_SUB / DATE_FORMAT」。
2. 增加 `normalizeDateFunctions` 兜底改写 MySQL 的 `INTERVAL` 与 `DATE_SUB/DATE_ADD` 两种写法；单位用 `(DAY|MONTH|YEAR|HOUR|MINUTE)S?` 匹配，避免 `DAY` 抢先匹配 `days` 留下多余字符。
3. LIMIT 判断改为正则 `(?i)\blimit\s+\d+`，任意位置都能识别。

验证：用上述原始 SQL 调用 `normalizeDateFunctions`，得到 `DATEADD('DAY', -30, CURRENT_DATE)`，末尾仍为单个 `LIMIT 5`；在 H2 中加载 `schema.sql`、`data.sql` 后执行成功，返回 4 个商品。

### 9.7 内存向量库的演示顺序

`SimpleVectorStore` 重启即空，若直接问问题，模型只能拿到「暂无表结构」的提示，生成的 SQL 往往字段编造。管理页面把「表结构入库」放在第二个标签页，并在问答页顶部提示先初始化，避免把「没初始化」误判为模型能力问题。

## 10. 避坑建议

- 生产环境把 `VectorStore` 换成 Milvus/Redis/Elasticsearch 实现即可，`SchemaVectorService` 之外无需改动；同时把表结构初始化改成「元数据变更时增量更新」。
- 表多时不要只靠 topK：先按业务域过滤（metadata 增加 `domain`），再做语义召回，能显著降低错表率。
- 业务知识要「一条一句话」，把口径写成可执行条件（例如「销售额只算 COMPLETED」），不要写成大段说明。
- SQL 护栏只能兜底，不能替代数据库只读账号；示例库请使用只读用户执行模型生成的 SQL。
- 结果总结会额外消耗一次模型调用，对延迟敏感的场景可以只在 `rowCount > 0` 且用户需要解释时开启。
