# 课程5：集成 Redis 的会话记忆 — 学习笔记

工程目录：`spring-ai2-alibaba-example-session-memory-redis`，端口 **8085**。

## 一、为什么需要自定义 SessionRepository

Spring AI 2.1.0 的 Session Memory API 把职责拆成三层：

| 层次 | 角色 | 本工程实现 |
|---|---|---|
| `ChatClient` + `SessionAdvisors` | 执行器：自动读历史、调模型、写回消息 | `sessionChatClient` |
| `SessionService` | 业务统一入口：create / find / append / getActiveMessages | `DefaultSessionService` |
| `SessionRepository` | 存储抽象：会话元数据 + 事件日志 | **`RedisSessionRepository`（自己写）** |

官方提供了 `InMemorySessionRepository`、JDBC 版 starter，但 **Redis 没有现成的 SessionRepository 实现**。因此要自己实现接口，把会话元数据与事件日志映射到 Redis 数据结构上。

注意不要引入 `chat-memory-repository-redis`：那是旧的 `ChatMemoryRepository` 体系，和 2.1.0 的 Session API 不是一套接口。

## 二、普通 Redis 就够了，不需要 RediSearch

- Session API 只要求：按 id 存取、按少量 metadata 键索引、顺序追加事件、按 event type/message type 过滤、按版本做 CAS。
- 这些操作用 Redis 原生结构即可：Hash 存元数据、List 存事件日志、Set 存索引、Lua 做原子 CAS。
- `findEvents` 的过滤/窗口逻辑直接调用框架标准实现 `EventFilter.apply(List)`，不需要服务器端全文检索。
- 只有全文搜索 `searchEvents(EventQuery)` 才可能用 RediSearch 加速；默认方法是把日志读出来在内存里匹配，本工程没覆盖，教学场景足够。

依赖只需要：

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-session</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-session-advisor</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

## 三、SessionRepository 真实接口（以 2.1.0 sources jar 为准）

解压核对：`jar xf ~/.m2/repository/org/springframework/ai/spring-ai-session/2.1.0/spring-ai-session-2.1.0-sources.jar`，查看 `SessionRepository.java`。必须实现的签名：

```java
Session save(Session session);
boolean saveIfAbsent(Session session);
Session findById(String sessionId);
List<Session> findByMetadata(String name, String value);
void delete(String sessionId);
int deleteExpiredSessions(Instant before);
void appendEvent(SessionEvent event);
boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion);
long getEventVersion(String sessionId);
List<SessionEvent> findEvents(String sessionId, EventFilter filter);
// default 方法，可不覆盖：
default List<SessionEvent> searchEvents(String sessionId, EventQuery query)
```

关键契约（实现时容易踩坑）：

1. `saveIfAbsent` 必须**原子**：并发创建同一 id 只能一个成功。`SessionService.create` 依赖它抛 `SessionAlreadyExistsException`。
2. `save` 更新元数据时必须保留原 `createdAt`，否则会话"出生时间"被改写。
3. `appendEvent` 按事件 id 幂等：重复 id 是重试，直接 no-op，**不能推进版本**。
4. `appendEvents` 是乐观锁：仅当 `getEventVersion(sessionId) == expectedVersion` 时整批写入，成功只把版本 **+1**（不管批里有几条）。
5. `findEvents` 返回顺序必须是日志顺序（oldest first），然后交给 `filter.apply(events)` 处理 activeView / lastN 窗口。
6. `SessionAttributes.PRINCIPAL_NAME`（值为 `principalName`）是每个存储都要索引的内置 key，用来查"某个用户有哪些会话"。

## 四、配置讲解

`application.yaml` 要点：

```yaml
spring:
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}   # 密钥只走环境变量
      chat:
        model: qwen-plus
  data:
    redis:
      url: redis://localhost:6379        # Spring Boot 自动配置 StringRedisTemplate
server:
  port: 8085
app:
  session:
    ttl-days: 30                         # 课程自定义：SessionService 默认 TTL
```

`AiConfiguration` 里三个 Bean：

- `sessionRepository()`：new `RedisSessionRepository()`，内部用 `@Resource` 注入 `StringRedisTemplate`。
- `sessionService(...)`：`DefaultSessionService.builder().sessionRepository(repo).defaultTimeToLive(Duration.ofDays(30)).allowSystemMessages(false).build()`。
- `sessionChatClient(...)`：`ChatClient.builder(chatModel).defaultAdvisors(SessionAdvisors.builder(sessionService).build()).build()`。

`allow-system-messages: false` 的含义：系统提示是"配置"，每次请求都随请求发送，不入库，避免和对话历史混在一起或被压缩掉。

## 五、代码讲解：Redis 数据结构设计

| Key | 类型 | 内容 | 用途 |
|---|---|---|---|
| `session:{id}` | Hash | `id`、`createdAt`、`expiresAt`、`metadata`(JSON)、`version` | 会话身份、TTL、用户归属、日志版本 |
| `session:{id}:events` | List | 每条事件一个 JSON 字符串，RPUSH 顺序追加 | 事件日志（append-only） |
| `session:{id}:event-ids` | Set | 事件 id | 幂等去重 |
| `user:{userId}:sessions` | Set | sessionId 列表 | `findByMetadata(principalName, userId)` |
| `sessions:all` | Set | 所有 sessionId | 过期扫描、其他 metadata key 的兜底查找 |

几个实现细节：

- **原子建会话**：`opsForHash().putIfAbsent(sessionKey, "id", id)`，相当于 Hash 版 `setIfAbsent`，抢到才写其他字段和索引。
- **事件序列化**：直接 `JSON.toJSONString(SessionEvent)` 会丢掉 `Message` 接口的实现类型。所以定义 `EventDto`，把事件拆成 `type`、`messageType`、`text`、`payload`、`metadata`、`messageMetadata` 等简单字段；读回时按 `MessageType` 重建 `UserMessage` / `AssistantMessage` / `SystemMessage` / `ToolResponseMessage`。
- **版本维护**：Hash 里的 `version` 字段，`appendEvent` 用 Lua `HINCRBY +1`；`appendEvents` 用 Lua 先比版本，一致才批量 `RPUSH` 并 `HINCRBY +1`，不一致返回 false。
- **幂等**：Lua 里先 `SADD session:{id}:event-ids <id>`，返回 0 说明事件已写过，直接返回，不写 List 也不加版本。
- **TTL**：`save`/`saveIfAbsent`/追加事件后按 `expiresAt` 给三个 key 统一 `expire`；`deleteExpiredSessions` 扫 `sessions:all` 按需级联删除。
- **用户归属写入**：流式接口通过 advisor context key 把 userId 写进 metadata：

```java
.advisors(advisors -> advisors
        .param(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY, sessionId)
        .param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                Map.of(SessionAttributes.PRINCIPAL_NAME, userId)))
```

首次 `findOrCreate` 建会话时该 metadata 落到 Redis Hash，同时写进 `user:{userId}:sessions` 索引。

## 六、api.http

`@baseUrl = http://localhost:8085`，覆盖：

1. `GET /memory/redis/chat/stream?sessionId=&userId=&question=`：SSE 流式带记忆对话。
2. `GET /memory/redis/history?sessionId=`：查看活动视图消息。
3. `DELETE /memory/redis/clear?sessionId=`：清空会话。
4. `GET /memory/redis/sessions?userId=`：按用户列会话。
5. 另含"换 sessionId 验证隔离"和"清空后再查历史为空"两组验收请求。

## 七、过程问题与解决

1. **接口签名与预期不一致**：课程说明里写的是 `findEvents(String, EventFilter)`，参数名无影响；`searchEvents` 实际签名是 `(String sessionId, EventQuery query)` 的 default 方法，不是必须实现的方法。以 sources jar 为准后按真实接口实现，编译通过。
2. **构造器注入与 @Resource 混用**：最初 `AiConfiguration` 里 `new RedisSessionRepository(stringRedisTemplate)`，但 Repository 没有对应构造器，编译报错。改为无参构造 + 字段 `@Resource` 注入，符合"注入用 @Resource"的要求，编译通过。
3. **Message 接口反序列化**：`SessionEvent` 里 `Message` 是接口，直接 JSON 往返会丢失实现类型。用自定义 `EventDto` 保存 `messageType`/`text`/`messageMetadata`，读取时按类型重建。
4. **并发一致性**：`appendEvent`/`appendEvents` 用 Redis Lua 脚本把去重、写日志、加版本放在一次原子执行里；`saveIfAbsent` 用 Hash `putIfAbsent` 原子抢占。

## 八、避坑清单

- 不要引入 `spring-ai-starter-model-session-redis` 或 `chat-memory-repository-redis`，它们不是 2.1.0 Session API 的 Redis Repository。
- 没有官方 Redis SessionRepository，必须自己实现，且 `saveIfAbsent` 与 `appendEvents` 的原子性不能省。
- 事件 id 去重不能靠"扫描 JSON 字符串包含 id"，可能误命中消息正文；本工程用独立 Set。
- 会话、事件、事件 id 三个 key 都要续 TTL，否则会出现"会话还在但历史没了"。
- 删除会话要同时清用户索引，否则 `/sessions` 会列出已删除的 id。
- `getActiveMessages` 走 `EventFilter.active()`，拿到的是活动视图；完整日志要用 `getEvents(sessionId, EventFilter.all())`。
- 工具调用/多模态消息的复杂 part 在本教学实现里只保留文本，生产场景应改用 `SessionEventCodec` 做完整编解码。

## 九、验收记录

- 编译命令（JDK 21）：

```bash
export JAVA_HOME=/Users/liurenkui/Library/Java/JavaVirtualMachines/openjdk-21.0.2/Contents/Home
cd spring-ai2-alibaba-example-session-memory-redis
./mvnw -q clean compile
```

- 结果：**BUILD SUCCESS**（退出码 0，无错误输出）。
- 未启动应用：按要求只做编译验证，本任务不依赖本机 Redis 是否运行。
