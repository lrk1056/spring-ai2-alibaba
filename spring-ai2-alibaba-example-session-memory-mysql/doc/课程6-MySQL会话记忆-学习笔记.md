# 课程6：集成 MySQL 的会话记忆学习笔记

## 1. 课程目标与知识点

- **会话不再放内存**：ChatClient 本身无状态，会话状态由 `SessionService` 管理；本工程用 starter 自动装配的 `JdbcSessionRepository` 把会话落到 MySQL，服务重启后历史还在。
- **SessionAdvisors 是"挂件"**：`SessionAdvisors.builder(sessionService).build()` 一次性装好 `SessionTurnAdvisor`（建会话/收尾/压缩）+ `SessionMemoryAdvisor`（装历史/存消息）；调用时用 `SessionAdvisors.session(sessionId)` 把会话 id 放进上下文，不传会直接抛异常——故意的，避免不同用户聊天串味。
- **三张物理表**：`AI_SESSION`（会话身份）、`AI_SESSION_INDEX`（索引属性，含归属人）、`AI_SESSION_EVENT`（消息与自定义事件日志）。
- **MyBatis-Plus 直接查库**：用 boot4 starter + 注解 `@Select` 演示"绕过 SessionService、直接用 ORM 查会话列表"，并借此看清归属人到底存在哪张表。
- **initialize-schema 默认 embedded**：MySQL 不是内嵌库，必须显式配 `always` 才会启动建表。

## 2. 依赖与版本

| 依赖 | 作用 |
|---|---|
| `spring-boot-starter-webmvc` 4.2.0 | Web MVC（Boot 4 中 web starter 名为 webmvc） |
| `com.alibaba.cloud.ai:spring-ai-alibaba-starter-dashscope` 2.1.0.1 | 原生 DashScope starter，自动装配 `DashScopeChatModel` |
| `org.springframework.ai:spring-ai-starter-model-session-jdbc` 2.1.0 | Session Memory JDBC starter：核心 session + advisor + JDBC 仓库 + 自动配置，版本由 `spring-ai-bom` 管理 |
| `com.mysql:mysql-connector-j` | MySQL 驱动，scope=runtime，版本由 Spring Boot parent 管理 |
| `com.baomidou:mybatis-plus-spring-boot4-starter` 3.5.19 | **Boot 4 专用**：MyBatis-Plus 自动装配（`SqlSessionFactory` 等）；boot3 starter 在 Boot 4 下不兼容，勿用 |
| `com.baomidou:mybatis-plus-jsqlparser` 3.5.19 | JSqlParser，分页等 SQL 解析能力依赖，与 starter 同版本 |
| `spring-ai-bom` / `spring-ai-alibaba-bom` / `spring-ai-alibaba-extensions-bom` | 三个 BOM 同时 import，`spring-ai-bom` 放最前 |

## 3. 数据库表结构（关键：归属人在索引表，不在主表）

从 `spring-ai-session-jdbc-2.1.0-sources.jar` 的 `schema-mysql.sql` 实测确认：

- `AI_SESSION`：`id`、`created_at`、`expires_at`、`metadata`(JSON)、`event_version`——**没有 principal_name 列**。
- `AI_SESSION_INDEX`：`session_id`、`attr_name`、`attr_value`——归属人以 `attr_name='principalName'`、`attr_value=userId` 存在这里（`SessionAttributes.PRINCIPAL_NAME` 常量值就是 `"principalName"`）。
- `AI_SESSION_EVENT`：`seq`、`id`、`session_id`、`timestamp`、`event_type`、`message_type`、`message_content`、`payload`、`synthetic`、`metadata`——消息与非消息事件只追加不修改。

三表通过 `session_id → AI_SESSION.id` 外键级联（删会话时事件、索引一起清掉）。因此 MyBatis 查"某用户的会话"必须联 `AI_SESSION_INDEX`，直接写 `WHERE principal_name=?` 会报 `Unknown column`。

`SessionVo` 用 `@TableName("AI_SESSION")` 映射主表，但 `principalName` 用 `@TableField(exist = false)` 标记为非物理列——它由 `@Select` 的别名 `idx.attr_value AS principalName` 填充，既能映射查询结果，又不污染 `BaseMapper` 的 CRUD。

## 4. 配置逐项讲解

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/mydb?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: root
    password: "12345678"
    driver-class-name: com.mysql.cj.jdbc.Driver
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}   # 只从环境变量读，禁止硬编码
      chat:
        model: qwen-plus
    session:
      repository:
        jdbc:
          initialize-schema: always      # 默认 embedded，MySQL 下必须显式 always 才建表
          indexed-attributes:
            - principalName              # 内置归属人键，显式列出便于演示
```

- `initialize-schema: always`：Spring AI 对 embedded 库默认建表，MySQL 属外部库，默认不建——不显式配就 `Table 'AI_SESSION' doesn't exist`。
- `indexed-attributes`：可索引的自定义元数据 key，供 `findByMetadata` 查询；`principalName` 是内置归属人键（每个 repository 都会索引），这里显式列出做教学对照。
- `allow-system-messages: false`：系统提示是"配置"不是"对话"，默认不入库。

## 5. 核心代码讲解

- `SessionMemoryMysqlApplication.java`：`@MapperScan("com.lrk.mapper")` 把 Mapper 注册为 Bean；SessionService/JdbcSessionRepository 由 starter 自动装配。
- `config/AiConfiguration.java`：唯一 `ChatClient` Bean，挂 `SessionAdvisors.builder(sessionService).build()`；注入 `DashScopeChatModel` 与 starter 提供的 `SessionService`。
- `model/SessionVo.java`：`@Data` + `@TableName("AI_SESSION")`，字段 `id` / `principalName` / `createdAt`（LocalDateTime）。
- `mapper/SessionMapper.java`：继承 `BaseMapper<SessionVo>`，用 `@Select` 写联表注解查询 `findByUserId(userId)`，不写 XML。
- `controller/SessionMemoryMysqlController.java`：
  - `GET /memory/mysql/chat/stream`：Flux 流式带记忆；用 `SessionAdvisors.session(sessionId).accept(a)` 传会话 id，并用 `SESSION_METADATA_CONTEXT_KEY` 在**首次建会话**时写入 `principalName` 元数据（否则索引表没有归属人行）。
  - `GET /memory/mysql/history`：`getActiveMessages(sessionId)` 返回模型实际看到的活动视图消息。
  - `DELETE /memory/mysql/clear`：`sessionService.delete(sessionId)` 级联删除。
  - `GET /memory/mysql/sessions`：`sessionMapper.findByUserId(userId)` 注解查询，演示 ORM 直查，不走 `findByMetadata`。

## 6. api.http 使用

先确保本机 MySQL 有 `mydb` 库、`AI_DASHSCOPE_API_KEY` 已导出，启动应用后按顺序跑 `api.http` 的 5 个请求：先流式对话两轮（同 sessionId）写入会话与归属人索引，再查 history、查 sessions 列表，最后 clear 清空。中文 `question` 用 IDE HTTP Client 会自动编码，curl 请用 `--get --data-urlencode`。

## 7. 过程问题与解决

| 现象 | 原因 | 解决 |
|---|---|---|
| Mapper 草稿写 `WHERE principal_name = #{userId}` 查不到且报错 | 真实 `AI_SESSION` 表没有 `principal_name` 列，归属人在 `AI_SESSION_INDEX` 的 `attr_value` | 改为联表 `@Select`，按 `attr_name='principalName' AND attr_value=#{userId}` 过滤，并以别名映射结果 |
| 担心列名写死出错 | 官方 schema 未直接给出 Java 侧映射 | 解压 `spring-ai-session-jdbc` sources jar 读 `schema-mysql.sql` 核实三表列定义后再写 SQL |
| 会话列表按 userId 查不到刚聊的会话 | 会话首次由 advisor 创建时没写归属人元数据，索引表无行 | 调用时用 `SESSION_METADATA_CONTEXT_KEY` 传 `Map.of(SessionAttributes.PRINCIPAL_NAME, userId)`，仅在首次建会话生效 |
| Boot 4 下 MyBatis-Plus starter 选择 | boot3 starter 与 Boot 4 自动配置不兼容 | 用 `mybatis-plus-spring-boot4-starter:3.5.19`，并配同版本 `mybatis-plus-jsqlparser` |

## 8. 避坑实践

- 三张表的建表由 `initialize-schema=always` 完成，首次启动前确认 MySQL 里已有 `mydb` 库，否则连库失败。
- `principalName` 只在会话**首次创建**时通过 `SESSION_METADATA_CONTEXT_KEY` 写入；已存在的会话不会补写，测试请换新的 sessionId。
- ChatClient 注入用 `@Resource`；模型类用 `@Data`；日志用 `@Slf4j`（本工程配置类无需日志对象）。
- 代码里 `@Select` 文本块用 Java 21 text block，注意保留换行与缩进，MySQL 可正常解析。
- 不要启动应用做验收（本机 MySQL 可能未开），本次只做编译验证。

## 9. 验收记录

- 环境：JDK 21，`JAVA_HOME` 显式指向 `/Users/liurenkui/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home`。
- `./mvnw -q clean compile`：**通过**（EXIT=0，无编译错误）。
- 未启动应用（MySQL 可能未启动），`api.http` 接口运行时行为未经真机验证，待本地 MySQL 就绪后按第 6 节顺序执行。
