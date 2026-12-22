# 课程19：NL2SQL 自然语言查询数据库 - 学习笔记

> 对应模块：`spring-ai2-alibaba-example-sql`（端口 8101）
> 原型来自 Spring AI Alibaba 官方 usecase 示例 `spring-ai-alibaba-sql-example`，按本仓库规范复刻为 Spring Boot 4.2 / Spring AI Alibaba 2.1.0.1 版本。

## 1. 本课程示例目标

- 理解 NL2SQL（自然语言转 SQL）的最小实现链路：自然语言问题 + 数据库表结构（DDL）→ 大模型生成 SQL → 校验 → JDBC 执行 → 返回结果。
- 掌握用 `ChatClient` + 提示词模板文件（`.st`）注入动态参数（`{question}`、`{ddl}`）的写法。
- 掌握最基本的安全边界：只放行 SELECT，写操作与超出表结构的问题直接拒绝（HTTP 417）。
- 体验 H2 内存库 + `spring.sql.init` 的零成本数据环境：启动即建表灌数据，无需外部数据库。

## 2. 项目结构

```text
spring-ai2-alibaba-example-sql/
├── api.http                                  # IDEA HTTP Client 可直接执行的请求示例
├── pom.xml
└── src/main/
    ├── java/com/lrk/
    │   ├── SqlApplication.java               # 启动类
    │   ├── config/AiConfiguration.java       # ChatClient Bean（SimpleLoggerAdvisor）
    │   ├── controller/SqlController.java     # /sql 接口：生成 → 校验 → 执行
    │   ├── exception/SqlGenerationException.java          # 非 SELECT 时抛出
    │   ├── exception/SqlGenerationExceptionHandler.java   # 统一转 HTTP 417 ProblemDetail
    │   └── model/SqlRequest.java             # 请求体 {question}
    │   └── model/SqlAnswer.java              # 响应体 {sqlQuery, results}
    └── resources/
        ├── application.yaml                  # 端口 8101、DashScope 配置、sql.init
        ├── schema.sql                        # 建表 DDL（Authors/Publishers/Books）
        ├── data.sql                          # 示例数据：4 作者、3 出版社、9 本书
        └── sql-prompt-template.st            # 提示词模板：{question} + {ddl}
```

## 3. 核心依赖说明

| 依赖 | 作用 |
|---|---|
| `spring-ai-alibaba-starter-dashscope` | DashScope 模型接入，自动配置 `DashScopeChatModel` 与 `ChatClient.Builder` |
| `spring-boot-starter-jdbc` | `DataSource` 自动配置 + `JdbcTemplate`，执行模型生成的 SELECT |
| `h2`（runtime） | 内存数据库，配合 `spring.sql.init` 自动执行 `schema.sql`/`data.sql` |

DashScope 密钥从环境变量 `AI_DASHSCOPE_API_KEY` 读取，禁止写入代码或配置文件。

## 4. 关键配置说明

`application.yaml`：

```yaml
spring:
  application:
    name: spring-ai2-alibaba-example-sql
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}
      chat:
        model: qwen-plus
  sql:
    init:
      mode: embedded

server:
  port: 8101
```

- `spring.sql.init.mode: embedded`：嵌入式数据库（H2）默认就会执行 `classpath:schema.sql` 与 `data.sql`，这里显式写出便于理解。真实数据库（MySQL 等）默认是 `embedded` 不生效，需要显式改 `always`。
- `server.port: 8101`：按仓库约定，端口 = 8000 + 课程编号。
- DashScope 部分与其他模块一致：`api-key` 走 `${AI_DASHSCOPE_API_KEY}`，模型 `qwen-plus`。

## 5. 核心代码讲解

### 5.1 提示词模板 `sql-prompt-template.st`

```text
给定 DDL 部分中的 DDL 语句，编写一条 SQL 查询来回答 QUESTION 部分中的问题。
DDL 就是数据库的全部表结构：它列出了数据库中实际存在的所有表和字段。
绝对不要杜撰 DDL 中不存在的表或字段：如果问题需要的表或字段不在 DDL 中，不要猜测生成 SQL，直接答复“该问题超出了表结构范围，无法回答”。
只能生成 select 查询。如果该问题会导致 insert、update 或 delete 操作，或者该查询会对 DDL 进行任何更改，直接答复“该操作不被支持，仅支持查询操作”。
如果问题无法回答，直接答复“该问题超出了表结构范围，无法回答”。

仅用原始 SQL 查询作答；拒绝时只输出上面的答复语句本身，不要使用 markdown、代码围栏或查询本身之外的任何其他标点符号。

QUESTION
{question}

DDL
{ddl}
```

模板规定了四条硬规则：
1. DDL 完备性声明：明确告诉模型“DDL 就是全部表结构”，杜绝它自行脑补 ORDERS 之类不存在的表；
2. 缺表/缺字段禁止猜测 SQL，必须用固定话术“该问题超出了表结构范围，无法回答”拒绝；
3. 只允许 SELECT，写操作用固定话术“该操作不被支持，仅支持查询操作”拒绝；
4. 只输出裸 SQL，不用 markdown 代码围栏。

拒绝话术固定为两句中文而不是让模型自由发挥，目的是让前端 417 的提示文案稳定、可预期；实测模型能可靠遵循（见第 7 节）。

### 5.2 SqlController：生成 → 校验 → 执行

```java
String schema = ddlResource.getContentAsString(StandardCharsets.UTF_8);

String query = chatClient.prompt()
        .user(userSpec -> userSpec
                .text(sqlPromptTemplateResource)   // 模板文件作为 user 消息
                .param("question", sqlRequest.getQuestion())
                .param("ddl", schema))
        .call()
        .content();

if (StrUtil.isNotBlank(query) && StrUtil.startWithIgnoreCase(query.trim(), "select")) {
    List<Map<String, Object>> results = jdbcTemplate.queryForList(query.trim());
    return new SqlAnswer(query.trim(), results);
}
throw new SqlGenerationException(query);
```

要点：

- `.text(resource)` 直接传 `Resource`（模板文件），`.param()` 注入 `{question}` 与 `{ddl}`，Spring AI 会完成占位符替换后作为 user 消息发送。
- 校验只做"以 select 开头（忽略大小写）"这一道闸门。生产环境还需结合只读账号、SQL 解析器（如 JSqlParser）白名单、结果行数/超时限制等纵深防御。
- 用 `StrUtil`（Hutool）做字符串判断，避免手写 null 检查。

### 5.3 异常处理：非 SELECT → HTTP 417

`SqlGenerationException` + `@RestControllerAdvice` 将模型拒绝的回复（如 "The operation isn't supported."）转成 417 `ProblemDetail`，前端拿到状态码就知道"模型没给 SQL"，而 detail 里是模型原话。

## 6. 接口参数说明

`POST /sql`，请求体：

| 字段 | 类型 | 说明 |
|---|---|---|
| `question` | String | 自然语言问题，可以是英文或中文 |

响应：

| 字段 | 类型 | 说明 |
|---|---|---|
| `sqlQuery` | String | 模型生成的 SQL |
| `results` | List<Map<String,Object>> | 每行一个 Map（列名 → 值） |

- SELECT 成功：200，`{"sqlQuery": "...", "results": [...]}`
- 模型拒绝（写操作/超出表结构）：417，detail 为固定中文话术（“该操作不被支持，仅支持查询操作”或“该问题超出了表结构范围，无法回答”）。
- 生成的 SQL 执行失败（引用不存在的表/字段）：417，detail 为后端兑底提示“生成的 SQL 引用了示例库中不存在的表或字段，已被安全拦截、未执行…”，同时服务端日志打印原始异常便于排查。前端不再出现 500。

## 7. api.http 使用说明

打开 `api.http`，先确认 `@baseUrl = http://localhost:8101`，逐条执行：

1. 正常问题：`How many books has Craig Walls written?` → 期望 200，`COUNT(*)` 为 4。
2. 关联查询：`List every book title with its publisher name` → 期望返回 9 行。
3. 写操作：`Delete all books written by Craig Walls` → 期望 417，提示操作不支持。
4. 超出表结构：`How many orders were placed last month?` → 期望 417，提示 DDL 不支持。

## 8. 编译、启动、验证步骤

```bash
# 编译（仓库根目录）
mvn -pl spring-ai2-alibaba-example-sql -am -DskipTests clean package

# 启动（需要 AI_DASHSCOPE_API_KEY 环境变量）
export AI_DASHSCOPE_API_KEY=sk-xxxx
mvn -pl spring-ai2-alibaba-example-sql spring-boot:run

# 快速验证
curl localhost:8101/sql -H "Content-Type: application/json" \
  -d '{"question":"How many books has Craig Walls written?"}'
```

## 9. 问题、避坑与延伸思考

- **Q: 模型输出了 ```sql 代码围栏导致执行失败？**
  模板里 "Answer with the raw SQL query only" 就是为它准备的。若仍偶发，可在执行前对输出做去围栏清洗（strip markdown fence），或降低 temperature。
- **Q: 为什么不用 @Select 注解或 MyBatis？** 本课程的重点是"模型生成的 SQL 直接执行"，`JdbcTemplate.queryForList` 是最短路径；MyBatis 适合固定 SQL 的工程化场景。
- **Q: 为什么 SELECT 判断用 startWithIgnoreCase 而不是正则校验？** 课程示例求最小可运行；正则/SQL 解析白名单是生产级加固方向，见 5.2 要点。
- **Q: 换成 MySQL 怎么改？** 把 H2 换成 `mysql-connector-j`，配置 datasource 四件套，`spring.sql.init.mode` 改 `always`（或用 Flyway 管理建表）。注意 LLM 生成的 SQL 方言要和目标库一致，可在 DDL 注入时一并告知数据库类型。
- **延伸**：仓库课程11/13/18 已经演示过"向量检索 + RAG"，本课程补齐"结构化数据查询"这条腿。生产级 NL2SQL 通常还会做：schema linking（只注入相关表）、少样本示例（few-shot）、SQL 合法性校验与自动重试、多轮对话澄清。原版示例中 `How many books has Craig Walls written?` → `SELECT COUNT(*) ... WHERE Authors.firstName='Craig' AND lastName='Walls'` 的效果，qwen-plus 一样可以达到。
