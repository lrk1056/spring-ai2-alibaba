package com.lrk.repository;

import com.alibaba.fastjson2.JSON;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.util.Assert;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 基于普通 Redis 的 SessionRepository 实现（Spring AI 2.1.0 没有官方 Redis 版）。
 *
 * <p>Redis 数据结构设计：
 * <ul>
 *   <li>{@code session:{id}}：Hash，存 id / createdAt / expiresAt / metadata(JSON) / version。</li>
 *   <li>{@code session:{id}:events}：List，按追加顺序存每个事件的 JSON 字符串。</li>
 *   <li>{@code session:{id}:event-ids}：Set，事件 id 去重（幂等重试）。</li>
 *   <li>{@code user:{userId}:sessions}：Set，用户索引，支撑 findByMetadata(principalName, userId)。</li>
 *   <li>{@code sessions:all}：Set，全量会话 id，支撑过期清理和其他 metadata 键的查找。</li>
 * </ul>
 *
 * <p>事件序列化用 fastjson2 转成自定义 DTO（事件 JSON 里带消息类型/文本/消息元数据），
 * 读回时再按 MessageType 重建 Spring AI Message；避免直接序列化 Message 接口导致类型丢失。
 * 这是教学级实现：文本消息完整往返，工具调用/多模态等复杂消息只保留文本。
 */
@Slf4j
public class RedisSessionRepository implements SessionRepository {

    private static final String SESSION_PREFIX = "session:";
    private static final String EVENTS_SUFFIX = ":events";
    private static final String EVENT_IDS_SUFFIX = ":event-ids";
    private static final String USER_PREFIX = "user:";
    private static final String USER_SESSIONS_SUFFIX = ":sessions";
    private static final String ALL_SESSIONS_KEY = "sessions:all";

    private static final String FIELD_ID = "id";
    private static final String FIELD_CREATED_AT = "createdAt";
    private static final String FIELD_EXPIRES_AT = "expiresAt";
    private static final String FIELD_METADATA = "metadata";
    private static final String FIELD_VERSION = "version";

    /** 单条追加：SADD 做事件 id 去重，RPUSH 写日志，HINCRBY 推进版本，Lua 内一次执行。 */
    private static final DefaultRedisScript<Long> APPEND_EVENT_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return -1 end
            if redis.call('SADD', KEYS[3], ARGV[1]) == 0 then return 0 end
            redis.call('RPUSH', KEYS[2], ARGV[2])
            redis.call('HINCRBY', KEYS[1], 'version', 1)
            return 1
            """, Long.class);

    /** 批量追加：先比版本，再检查 id 冲突，最后一次性写入，成功只把版本加 1。 */
    private static final DefaultRedisScript<Long> APPEND_EVENTS_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return -1 end
            local current = tonumber(redis.call('HGET', KEYS[1], 'version') or '0')
            if current ~= tonumber(ARGV[1]) then return 0 end
            local count = tonumber(ARGV[2])
            for i = 1, count do
                if redis.call('SISMEMBER', KEYS[3], ARGV[2 + i]) == 1 then return -2 end
            end
            for i = 1, count do
                redis.call('SADD', KEYS[3], ARGV[2 + i])
                redis.call('RPUSH', KEYS[2], ARGV[2 + count + i])
            end
            redis.call('HINCRBY', KEYS[1], 'version', 1)
            return 1
            """, Long.class);

    /**
     * 必须显式指定 Bean 名：@Resource 默认先按字段名匹配，若字段名叫 redisTemplate
     * 会命中 Boot 自动配置的 RedisTemplate&lt;Object, Object&gt;，从而抛 BeanNotOfRequiredTypeException。
     */
    @Resource(name = "stringRedisTemplate")
    private StringRedisTemplate stringRedisTemplate;

    // ------------------------------------------------------------------ Sessions

    @Override
    public Session save(Session session) {
        Assert.notNull(session, "session must not be null");
        var hash = stringRedisTemplate.opsForHash();
        String key = sessionKey(session.id());

        // 已存在则保留原始 createdAt；这是 save 与 saveIfAbsent 的差别
        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_ID, session.id());
        if (hash.hasKey(key, FIELD_CREATED_AT) != Boolean.TRUE) {
            fields.put(FIELD_CREATED_AT, session.createdAt().toString());
        }
        fields.put(FIELD_METADATA, JSON.toJSONString(session.metadata()));
        fields.put(FIELD_VERSION, String.valueOf(getEventVersion(session.id())));
        hash.putAll(key, fields);

        if (session.expiresAt() != null) {
            hash.put(key, FIELD_EXPIRES_AT, session.expiresAt().toString());
        }
        else {
            hash.delete(key, FIELD_EXPIRES_AT);
        }
        refreshTtl(session.id(), session.expiresAt());
        indexSession(session);
        return session;
    }

    @Override
    public boolean saveIfAbsent(Session session) {
        Assert.notNull(session, "session must not be null");
        var hash = stringRedisTemplate.opsForHash();
        String key = sessionKey(session.id());

        // putIfAbsent = Hash 版 setIfAbsent：原子抢占 id，并发创建只有一个能成功
        if (hash.putIfAbsent(key, FIELD_ID, session.id()) != Boolean.TRUE) {
            return false;
        }
        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_CREATED_AT, session.createdAt().toString());
        fields.put(FIELD_METADATA, JSON.toJSONString(session.metadata()));
        fields.put(FIELD_VERSION, "0");
        if (session.expiresAt() != null) {
            fields.put(FIELD_EXPIRES_AT, session.expiresAt().toString());
        }
        hash.putAll(key, fields);

        refreshTtl(session.id(), session.expiresAt());
        indexSession(session);
        return true;
    }

    @Override
    public Session findById(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be null or empty");
        var hash = stringRedisTemplate.opsForHash();
        String key = sessionKey(sessionId);
        // 会话以 createdAt 是否存在作为存在性标记；其余字段可能为空，交给 Optional 处理
        return Optional.ofNullable(hash.get(key, FIELD_CREATED_AT))
                .map(Object::toString)
                .map(created -> Session.builder()
                        .id(sessionId)
                        .createdAt(Instant.parse(created))
                        .expiresAt(readExpiresAt(sessionId))
                        .metadata(parseMap(hash.get(key, FIELD_METADATA)))
                        .build())
                .orElse(null);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        Assert.hasText(name, "name must not be null or empty");
        Assert.notNull(value, "value must not be null");

        // principalName 走专用 Set 索引；其他 key 扫描全量会话（教学实现，数据量小够用）
        Set<String> candidateIds;
        if (SessionAttributes.PRINCIPAL_NAME.equals(name)) {
            candidateIds = stringRedisTemplate.opsForSet().members(userKey(value));
        }
        else {
            candidateIds = stringRedisTemplate.opsForSet().members(ALL_SESSIONS_KEY);
        }
        if (CollUtil.isEmpty(candidateIds)) {
            return List.of();
        }
        return candidateIds.stream()
                .map(this::findById)
                .filter(Objects::nonNull)
                .filter(session -> session.metadata().containsKey(name)
                        && value.equals(String.valueOf(session.metadata().get(name))))
                .sorted(Comparator.comparing(Session::createdAt).thenComparing(Session::id))
                .toList();
    }

    @Override
    public void delete(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be null or empty");
        // 删除前先摘掉用户索引和全量索引，避免留下指向已删会话的脏 id
        Optional.ofNullable(findById(sessionId))
                .map(Session::metadata)
                .map(metadata -> metadata.get(SessionAttributes.PRINCIPAL_NAME))
                .ifPresent(principal -> stringRedisTemplate.opsForSet()
                        .remove(userKey(String.valueOf(principal)), sessionId));
        stringRedisTemplate.opsForSet().remove(ALL_SESSIONS_KEY, sessionId);
        stringRedisTemplate.delete(List.of(sessionKey(sessionId), eventsKey(sessionId), eventIdsKey(sessionId)));
    }

    @Override
    public int deleteExpiredSessions(Instant before) {
        Assert.notNull(before, "before must not be null");
        Set<String> allIds = stringRedisTemplate.opsForSet().members(ALL_SESSIONS_KEY);
        if (CollUtil.isEmpty(allIds)) {
            return 0;
        }
        int deleted = 0;
        for (String sessionId : allIds) {
            boolean expired = Optional.ofNullable(stringRedisTemplate.opsForHash()
                            .get(sessionKey(sessionId), FIELD_EXPIRES_AT))
                    .map(Object::toString)
                    .map(Instant::parse)
                    .filter(time -> time.isBefore(before))
                    .isPresent();
            if (expired) {
                delete(sessionId);
                deleted++;
            }
        }
        return deleted;
    }

    // ------------------------------------------------------------------- Events

    @Override
    public void appendEvent(SessionEvent event) {
        Assert.notNull(event, "event must not be null");
        String sessionId = event.getSessionId();
        Long result = stringRedisTemplate.execute(APPEND_EVENT_SCRIPT,
                List.of(sessionKey(sessionId), eventsKey(sessionId), eventIdsKey(sessionId)),
                event.getId(), serialize(event));
        long code = Optional.ofNullable(result).orElse(-1L);
        if (code == -1L) {
            throw new IllegalArgumentException("Session not found: " + sessionId);
        }
        if (code == 0L) {
            // 同 id 重试：幂等 no-op，不推进版本
            log.debug("事件 {} 已存在，跳过重复追加", event.getId());
            return;
        }
        refreshTtl(sessionId, readExpiresAt(sessionId));
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        Assert.hasText(sessionId, "sessionId must not be null or empty");
        Assert.notEmpty(events, "events must not be empty");

        // ARGV 布局：1=期望版本，2=条数，3..2+n=事件 id，3+n..=事件 JSON
        List<Object> args = new ArrayList<>();
        args.add(String.valueOf(expectedVersion));
        args.add(String.valueOf(events.size()));
        for (SessionEvent event : events) {
            Assert.isTrue(sessionId.equals(event.getSessionId()),
                    () -> "Event '" + event.getId() + "' belongs to another session");
            args.add(event.getId());
        }
        for (SessionEvent event : events) {
            args.add(serialize(event));
        }

        Long result = stringRedisTemplate.execute(APPEND_EVENTS_SCRIPT,
                List.of(sessionKey(sessionId), eventsKey(sessionId), eventIdsKey(sessionId)),
                args.toArray());
        long code = Optional.ofNullable(result).orElse(-1L);
        if (code == -1L) {
            throw new IllegalArgumentException("Session not found: " + sessionId);
        }
        if (code == -2L) {
            throw new IllegalArgumentException("Duplicate event id in session " + sessionId);
        }
        if (code == 1L) {
            refreshTtl(sessionId, readExpiresAt(sessionId));
            return true;
        }
        return false; // 版本已被别人推进，本次不写入
    }

    @Override
    public long getEventVersion(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be null or empty");
        Object version = stringRedisTemplate.opsForHash().get(sessionKey(sessionId), FIELD_VERSION);
        return Optional.ofNullable(version).map(Object::toString).map(Long::parseLong).orElse(0L);
    }

    @Override
    public List<SessionEvent> findEvents(String sessionId, EventFilter filter) {
        Assert.hasText(sessionId, "sessionId must not be null or empty");
        Assert.notNull(filter, "filter must not be null");
        List<String> jsons = stringRedisTemplate.opsForList().range(eventsKey(sessionId), 0, -1);
        if (CollUtil.isEmpty(jsons)) {
            return List.of();
        }
        // 先按 Log 顺序全部反序列化，再交给框架标准过滤器处理窗口/激活视图
        List<SessionEvent> all = new ArrayList<>(jsons.size());
        for (String json : jsons) {
            Optional.ofNullable(deserialize(json)).ifPresent(all::add);
        }
        return filter.apply(all);
    }

    // ------------------------------------------------------------------ 内部工具

    private String sessionKey(String sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    private String eventsKey(String sessionId) {
        return sessionKey(sessionId) + EVENTS_SUFFIX;
    }

    private String eventIdsKey(String sessionId) {
        return sessionKey(sessionId) + EVENT_IDS_SUFFIX;
    }

    private String userKey(String userId) {
        return USER_PREFIX + userId + USER_SESSIONS_SUFFIX;
    }

    /** 新会话登记到全量集合，并按 principalName 建用户索引。 */
    private void indexSession(Session session) {
        stringRedisTemplate.opsForSet().add(ALL_SESSIONS_KEY, session.id());
        Object principal = session.metadata().get(SessionAttributes.PRINCIPAL_NAME);
        Optional.ofNullable(principal)
                .map(String::valueOf)
                .ifPresent(userId -> stringRedisTemplate.opsForSet().add(userKey(userId), session.id()));
    }

    private Instant readExpiresAt(String sessionId) {
        Object expires = stringRedisTemplate.opsForHash().get(sessionKey(sessionId), FIELD_EXPIRES_AT);
        return Optional.ofNullable(expires).map(Object::toString).map(Instant::parse).orElse(null);
    }

    /** 三个相关 key 一起续期：会话元数据、事件日志、事件 id 去重集合。 */
    private void refreshTtl(String sessionId, Instant expiresAt) {
        if (expiresAt == null) {
            return;
        }
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isZero() || ttl.isNegative()) {
            ttl = Duration.ofSeconds(1);
        }
        try {
            stringRedisTemplate.expire(sessionKey(sessionId), ttl);
            stringRedisTemplate.expire(eventsKey(sessionId), ttl);
            stringRedisTemplate.expire(eventIdsKey(sessionId), ttl);
        }
        catch (DataAccessException ex) {
            log.warn("刷新会话 {} 的 TTL 失败：{}", sessionId, ex.getMessage());
        }
    }

    private Map<String, Object> parseMap(Object json) {
        return Optional.ofNullable(json)
                .map(Object::toString)
                .filter(StrUtil::isNotBlank)
                .<Map<String, Object>>map(JSON::parseObject)
                .orElseGet(Map::of);
    }

    private String serialize(SessionEvent event) {
        EventDto dto = new EventDto();
        dto.setId(event.getId());
        dto.setSessionId(event.getSessionId());
        dto.setTimestamp(event.getTimestamp().toString());
        dto.setType(event.getType().name());
        dto.setPayload(event.getPayload());
        dto.setMetadata(event.getMetadata());
        if (event.hasMessage()) {
            Message message = event.getMessage();
            dto.setMessageType(message.getMessageType().name());
            dto.setText(message.getText());
            dto.setMessageMetadata(message.getMetadata());
        }
        return JSON.toJSONString(dto);
    }

    private SessionEvent deserialize(String json) {
        try {
            return Optional.ofNullable(JSON.parseObject(json, EventDto.class))
                    .map(dto -> {
                        SessionEvent.Builder builder = SessionEvent.builder()
                                .id(dto.getId())
                                .sessionId(dto.getSessionId())
                                .timestamp(Optional.ofNullable(dto.getTimestamp())
                                        .map(Instant::parse).orElseGet(Instant::now))
                                .type(EventType.of(dto.getType()))
                                .payload(Optional.ofNullable(dto.getPayload()).orElseGet(Map::of))
                                .metadata(Optional.ofNullable(dto.getMetadata()).orElseGet(Map::of));
                        Optional.ofNullable(dto.getMessageType())
                                .map(MessageType::valueOf)
                                .ifPresent(type -> builder.message(toMessage(type, dto.getText(),
                                        Optional.ofNullable(dto.getMessageMetadata()).orElseGet(Map::of))));
                        return builder.build();
                    })
                    .orElse(null);
        }
        catch (RuntimeException ex) {
            // 坏数据只跳过当前事件，不让整条历史读不出来
            log.warn("反序列化会话事件失败，跳过：{}，原因：{}", json, ex.getMessage());
            return null;
        }
    }

    /** 按 MessageType 重建消息；工具调用/多模态仅保留文本，教学示例够用。 */
    private Message toMessage(MessageType type, String text, Map<String, Object> metadata) {
        String safeText = StrUtil.nullToEmpty(text);
        return switch (type) {
            case USER -> UserMessage.builder().text(safeText).metadata(metadata).build();
            case ASSISTANT -> AssistantMessage.builder().content(safeText).properties(metadata).build();
            case SYSTEM -> SystemMessage.builder().text(safeText).metadata(metadata).build();
            case TOOL -> ToolResponseMessage.builder().parts(List.of()).metadata(metadata).build();
        };
    }

    /** 事件的持久化 DTO：把 Message 拆成简单字段，绕开接口类型的反序列化难题。 */
    @Data
    public static class EventDto {
        private String id;
        private String sessionId;
        private String timestamp;
        private String type;
        private String messageType;
        private String text;
        private Map<String, Object> payload = Map.of();
        private Map<String, Object> metadata = Map.of();
        private Map<String, Object> messageMetadata = Map.of();
    }
}
