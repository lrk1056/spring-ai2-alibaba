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

## 六、知识点详解：SessionRepository 关键类型与方法

### 6.1 Session 与事件模型

| 类型 | 所属包 | 作用 | 关键成员/构造 |
|---|---|---|---|
| `Session` | `org.springframework.ai.session` | 会话元数据快照 | `id()`、`createdAt()`、`expiresAt()`、`metadata()`；`builder().id(...).createdAt(...).expiresAt(...).metadata(Map).build()` |
| `SessionEvent` | `org.springframework.ai.session` | 只追加日志中的一条事件 | `getId()`、`getSessionId()`、`getTimestamp()`、`getType()`、`getMessage()`、`getPayload()`、`getMetadata()`；`builder()` 设置同名字段 |
| `EventType` | `org.springframework.ai.session` | 事件种类 | 内置 `MESSAGE`、`COMPACTION`；自定义用 `EventType.of("MY_APP.PROGRESS")`，名称须大写字母/数字/下划线/点 |
| `Message` | `org.springframework.ai.chat.messages` | 事件承载的消息 | `getText()`、`getMessageType()`；`MessageType` 含 `USER`、`ASSISTANT`、`SYSTEM`、`TOOL` |
| `EventFilter` | `org.springframework.ai.session` | 过滤事件、构造活动视图 | `EventFilter.all()`、`EventFilter.active()`、`builder().messageTypes(...).eventTypes(...).activeView(true).build()` |
| `EventQuery` | `org.springframework.ai.session` | 关键词检索与分页 | 由 `SessionService.searchEvents(sessionId, query)` 使用；`apply(List<SessionEvent>)` 返回匹配结果 |
| `SessionAttributes` | `org.springframework.ai.session` | 内置 metadata 键 | `PRINCIPAL_NAME`（归属人）、`AGENT_NAME` 等 |
| `SessionMemoryAdvisor` | `org.springframework.ai.session.advisor` | 会话读写 Advisor | `SESSION_ID_CONTEXT_KEY`、`SESSION_METADATA_CONTEXT_KEY`、`EVENT_FILTER_CONTEXT_KEY` |
| `StringRedisTemplate` | `org.springframework.data.redis.core` | Redis 命令入口 | `opsForHash()`、`opsForZSet()`、`opsForList()`、`execute(script, keys, args...)` |
| `DefaultRedisScript<T>` | `org.springframework.data.redis.core.script` | 承载 Lua 脚本 | `new DefaultRedisScript<>(script, Long.class)`；`setScriptText`、`setResultType` |

### 6.2 `SessionRepository` 方法逐项说明

| 方法 | 参数 | 返回/语义 |
|---|---|---|
| `save(Session)` | 会话元数据 | 返回保存后的 `Session`；存在则覆盖元数据，不删除事件 |
| `saveIfAbsent(Session)` | 会话元数据 | `true` 表示首次创建；`false` 表示 id 已存在（用于并发创建） |
| `findById(String)` | 会话 id | 不存在返回 `null`；存在则返回带 TTL 的 `Session` |
| `findByMetadata(String,String)` | 元数据键、值 | 返回匹配会话列表；本工程用 `user:{userId}:sessions` 索引避免全量扫描 |
| `delete(String)` | 会话 id | 删除会话 Hash、事件 Hash、事件 id ZSet 与用户索引 |
| `deleteExpiredSessions(Instant)` | 截止时间 | 返回删除数量；生产环境应由定时任务调用 |
| `appendEvent(SessionEvent)` | 单条事件 | 校验会话存在，追加事件并更新 TTL |
| `appendEvents(String,List<SessionEvent>,long)` | 会话 id、事件列表、期望版本 | 版本一致才写入，返回 `true`；否则 `false`（乐观锁） |
| `getEventVersion(String)` | 会话 id | 当前事件版本；用于 `appendEvents` 的 CAS |
| `findEvents(String,EventFilter)` | 会话 id、过滤器 | 返回过滤后的事件列表；`active()` 是活动视图，`all()` 是完整日志 |
| `searchEvents(String,EventQuery)` | 会话 id、查询 | 默认实现读全日志后在内存匹配；JDBC 等实现可下推到数据库 |

### 6.3 Redis Key 与字段

| Key/字段 | 类型 | 含义 |
|---|---|---|
| `session:{id}` | Hash | 会话元数据：`id`、`createdAt`、`expiresAt`、`metadata` 等 |
| `session:{id}:events` | List | 每条事件一个 JSON 字符串，`RPUSH` 顺序追加，保存事件正文 |
| `session:{id}:event-ids` | Set | 事件 id 集合，用于 `SADD` 幂等去重 |
| `user:{userId}:sessions` | Set | 用户到会话 id 的索引，供 `/sessions` 查询 |
| `sessions:all` | Set | 全部会话 id，供清理任务遍历 |
| TTL | 秒 | 上述会话相关 key 必须一起续期，避免“会话在、历史丢” |

`RedisSessionRepository` 的 `serialize`/`deserialize` 使用 fastjson2，把 `Message` 转成 `EventDto`；复杂工具调用/多模态 part 目前只保留文本，生产应换成 `SessionEventCodec`。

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

## 九、扩展：不降级直接用 Redisson —— 换客户端，不换接口

参考项目 `spring-ai-alibaba-chat-memory-example` 里的 `RedissonRedisChatMemoryRepository` 容易让人产生"Redis 会话存储可以直接换成 Redisson"的印象。先把结论说清楚：

- **那个类本身复用不了**：它实现的是旧版 `ChatMemoryRepository` 接口（chat-memory 体系），而本工程的 `SessionRepository` 是 2.1.0 Session API 的接口，两者互不兼容；它也拿不出 TTL、版本 CAS、事件幂等、用户索引这些 Session API 要求的能力。
- **但"用 Redisson 作为 Redis 客户端"完全可行**：接口仍是 `SessionRepository`，上层 `DefaultSessionService` / `SessionAdvisors` / Controller 一行不改，只把 `RedisSessionRepository` 内部的 `StringRedisTemplate` 换成 `RedissonClient`。也就是说，参考项目真正可借鉴的是它**对 Redisson 的使用方式**（连接配置：host / port / password / timeout），而不是那个 Repository 类。这就是"不降级的 Redisson 方案"。

| 对比项 | 参考项目的用法 | 本节方案 |
|---|---|---|
| 接口体系 | `ChatMemoryRepository`（旧） | `SessionRepository`（2.1.0，不降级） |
| Redisson 的角色 | 存储实现的一部分（`RedissonRedisChatMemoryRepository` 内部） | 纯 Redis 客户端，Repository 仍自己实现 |
| 上层装配 | `MessageWindowChatMemory` + `MessageChatMemoryAdvisor` | `DefaultSessionService` + `SessionAdvisors`（保持不变） |
| 数据模型 | conversationId → 消息平铺 | 会话元数据 + 事件日志 + 索引（全保留） |

### 9.1 依赖

```xml
<!-- Redisson 4.x 线：社区已有 4.5.0 配 Spring Boot 4 + Spring AI 2.0 的脚手架案例（2026-06 报道），
     写本文时以 Maven Central 最新 4.x 为准。 -->
<dependency>
    <groupId>org.redisson</groupId>
    <artifactId>redisson</artifactId>
    <version>4.5.0</version>
</dependency>
```

### 9.2 两种接入方式

**方式 A：并存（课程推荐，改动最小）** —— 不用 starter，只加 `redisson` 核心包，自己声明 `RedissonClient`。现有 Lettuce + `StringRedisTemplate` 原样保留，两套客户端指向同一个 Redis：

```java
@Configuration
public class RedissonConfiguration {

    /** destroyMethod = shutdown：应用关闭时释放 Redisson 的连接与线程池 */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient() {
        Config config = new Config();
        config.useSingleServer()
              .setAddress("redis://localhost:6379")   // 对应参考项目 builder 的 host/port
              .setTimeout(3000)                        // 对应参考项目 builder 的 timeout
              .setConnectionPoolSize(16);
        return Redisson.create(config);
    }
}
```

**方式 B：完全接管** —— 换成 `redisson-spring-boot-starter`，它注册的 `RedissonConnectionFactory` 会替代 Lettuce 成为 `RedisConnectionFactory`，已有 `StringRedisTemplate` 代码不用改就能继续跑（底层通道换了）。适合生产上想统一客户端的场景；注意 `spring.data.redis.url` 这种 URL 写法 Redisson 不一定识别，连接参数建议 host/port 显式配置并实测。

### 9.3 操作迁移对照

第五章那张 Redis key 表**完全不变**（Hash 元数据 / List 事件日志 / Set 索引与去重），现有数据零迁移，只是命令通道换名字：

| 现在（StringRedisTemplate） | 换成 Redisson | 说明 |
|---|---|---|
| `opsForHash().putIfAbsent(key, "id", id)` | `getMap(key, StringCodec.INSTANCE).putIfAbsent("id", id)` | 底层同为 HSET NX，原子抢占语义不变 |
| `opsForHash().putAll / get / delete` | `RMap.putAll / get / remove` | 同为 Hash 命令 |
| `opsForList().range(key, 0, -1)` | `getList(key).readAll()`（或 `range(0, -1)`） | 读全量事件日志 |
| `opsForList().rightPush(...)` | `getList(key).add(...)` | RPUSH，追加语义不变 |
| `opsForSet().add / members / remove` | `RSet.add / readAll / remove` | 用户索引、全量索引、事件 id 去重 |
| `execute(APPEND_EVENT_SCRIPT, keys, args...)` | `getScript(StringCodec.INSTANCE).eval(READ_WRITE, lua, ReturnType.INTEGER, keys, args...)` | **Lua 脚本原样复用**，KEYS/ARGV 约定不变 |
| `expire(key, ttl)` × 3 | `getMap / getList / getSet(...).expire(ttl)` | 所有 R 对象实现 `RExpirable`，三 key 一起续期的逻辑照搬 |

关键点：**两段 Lua 脚本不需要重写**。`appendEvent` / `appendEvents` 的脚本按同一套 KEYS/ARGV 约定直接交给 `RScript.eval` 执行，原子性（去重 + 写日志 + 推版本）不受影响。

### 9.4 改造后的 Repository 骨架

只展示有代表性的方法，其余方法与第五章逐项对应：

```java
public class RedissonSessionRepository implements SessionRepository {

    @Resource
    private RedissonClient redissonClient;

    @Override
    public boolean saveIfAbsent(Session session) {
        // 显式 StringCodec：Redisson 默认是 Jackson 编解码器，不指定会把字符串存成带引号的 JSON
        RMap<String, String> map = redissonClient.getMap(sessionKey(session.id()), StringCodec.INSTANCE);
        if (!Boolean.TRUE.equals(map.putIfAbsent("id", session.id()))) {
            return false;
        }
        Map<String, String> fields = new HashMap<>();
        fields.put("createdAt", session.createdAt().toString());
        fields.put("metadata", JSON.toJSONString(session.metadata()));
        fields.put("version", "0");
        if (session.expiresAt() != null) {
            fields.put("expiresAt", session.expiresAt().toString());
        }
        map.putAll(fields);
        refreshTtl(session.id(), session.expiresAt());
        indexSession(session);
        return true;
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        // ARGV 布局与第五章完全一致：1=期望版本，2=条数，3..=事件 id，后半段=事件 JSON
        List<Object> args = new ArrayList<>();
        args.add(String.valueOf(expectedVersion));
        args.add(String.valueOf(events.size()));
        events.forEach(e -> args.add(e.getId()));
        events.forEach(e -> args.add(serialize(e)));

        Long code = redissonClient.getScript(StringCodec.INSTANCE).eval(
                RScript.Mode.READ_WRITE, APPEND_EVENTS_LUA, RScript.ReturnType.INTEGER,
                List.of(sessionKey(sessionId), eventsKey(sessionId), eventIdsKey(sessionId)),
                args.toArray());
        // 返回码语义与 StringRedisTemplate.execute 相同：
        // 1 成功；0 版本冲突返回 false；-1 会话不存在、-2 事件 id 重复，抛与现有实现相同的 IllegalArgumentException
        return code != null && code == 1L;
    }

    private void refreshTtl(String sessionId, Instant expiresAt) {
        if (expiresAt == null) {
            return;
        }
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isZero() || ttl.isNegative()) {
            ttl = Duration.ofSeconds(1);
        }
        redissonClient.getMap(sessionKey(sessionId), StringCodec.INSTANCE).expire(ttl);
        redissonClient.getList(eventsKey(sessionId), StringCodec.INSTANCE).expire(ttl);
        redissonClient.getSet(eventIdsKey(sessionId), StringCodec.INSTANCE).expire(ttl);
    }
}
```

`AiConfiguration` 里只改 `sessionRepository()` 的注入（`RedisSessionRepository` → `RedissonSessionRepository`），`sessionService`、`sessionChatClient`、Controller、api.http 全部不动。

### 9.5 补充避坑清单

- **编解码器必须显式 StringCodec**：Redisson 默认 JsonJacksonCodec 会把 String 值序列化成带引号的 JSON 字符串，与 StringRedisTemplate 写入的数据互不兼容；方式 A 两种客户端并存时尤其致命。
- **版本核对**：Redisson 4.5.0 与 Spring Boot 4.2 的组合有社区案例但本仓库未实测；引入后先 `mvn dependency:tree` 确认解析到的 `redisson-spring-data` 模块，方式 B 下再确认连接工厂确实被 Redisson 接管。
- **RScript 参数类型**：eval 的 keys/values 都是 Object，默认走编解码器；统一 `getScript(StringCodec.INSTANCE)` 才能让脚本里的 `tonumber(ARGV[1])`、`SISMEMBER` 按原始字符串工作。
- **并存时的连接数**：方式 A 下 Lettuce 与 Redisson 各有一个连接池，课程场景无所谓；生产二选一，或用方式 B 统一。

### 9.6 什么时候值得换

- 需要 Redisson 生态能力时才换：用 `RLock` 管理 compaction 的并发、用 `RScheduledExecutorService` / 延迟队列替代 `deleteExpiredSessions` 的全量扫描定时任务、更好的哨兵/集群拓扑管理。
- 只为了"和参考项目写法一致"而换：收益有限——那个 Repository 类本身复用不了（接口不同），换的只是传输层。
