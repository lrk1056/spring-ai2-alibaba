package com.lrk.config;

import io.agentscope.runtime.sandbox.box.BaseSandbox;
import io.agentscope.runtime.sandbox.box.BrowserSandbox;
import io.agentscope.runtime.sandbox.manager.SandboxService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 沙箱会话注册表：按 sessionId 缓存沙箱实例，实现容器复用。
 *
 * <p>运行时的容器是惰性创建的：{@code new BaseSandbox(...)} 只建对象不碰 Docker，
 * 首次工具调用时才通过 {@code initializeSandbox()} 拉起容器，并把容器 ID 缓存在 Sandbox 实例里——之后该实例的所有工具调用都复用同一容器（会话内状态也随之保留）。
 * 因此复用的关键是：同一个 sessionId 始终拿到同一个 Sandbox 实例。</p>
 *
 * <p>本注册表做的三件事：</p>
 * <ul>
 *   <li>缓存：sessionId → (BaseSandbox, BrowserSandbox)，相同会话拿到相同实例；</li>
 *   <li>回收：定时扫描，空闲超过阈值的会话调用 close() 停掉并删除容器；</li>
 *   <li>兜底：应用关闭时全量清理。</li>
 * </ul>
 */
@Slf4j
@Component
public class SandboxSessionRegistry {

    private static final String DEFAULT_USER = "default-user";

    private final SandboxService sandboxService;

    /**
     * 会话空闲多久后回收容器（分钟）
     */
    private final long idleTimeoutMinutes;

    private final Map<String, SessionEntry> sessions = new ConcurrentHashMap<>();

    public SandboxSessionRegistry(SandboxService sandboxService, @Value("${sandbox.session.idle-timeout-minutes:30}") long idleTimeoutMinutes) {
        this.sandboxService = sandboxService;
        this.idleTimeoutMinutes = idleTimeoutMinutes;
    }

    /**
     * 取（或创建）该会话的代码执行沙箱（Python / Shell）
     */
    public BaseSandbox base(String sessionId) {
        return entry(sessionId).base;
    }

    /**
     * 取（或创建）该会话的浏览器沙箱
     */
    public BrowserSandbox browser(String sessionId) {
        return entry(sessionId).browser;
    }

    /**
     * 立即释放某个会话的沙箱容器（供"重置会话"接口调用）
     */
    public void release(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        SessionEntry entry = sessions.remove(sessionId.trim());
        if (entry != null) {
            closeQuietly(entry, sessionId);
        }
    }

    private SessionEntry entry(String sessionId) {
        SessionEntry entry = sessions.computeIfAbsent(sessionId, key -> {
            SessionEntry created = new SessionEntry(
                    new BaseSandbox(sandboxService, DEFAULT_USER, key),
                    new BrowserSandbox(sandboxService, DEFAULT_USER, key)
            );
            log.info("注册沙箱会话 {}（容器在首次工具调用时惰性创建）", key);
            return created;
        });
        entry.lastUsedAt = System.currentTimeMillis();
        return entry;
    }

    /**
     * 每分钟扫描一次，回收空闲会话的容器
     */
    @Scheduled(fixedDelay = 60_000)
    public void recycleIdleSessions() {
        long idleThreshold = idleTimeoutMinutes * 60_000;
        long now = System.currentTimeMillis();
        sessions.forEach((sessionId, entry) -> {
            if (now - entry.lastUsedAt >= idleThreshold && sessions.remove(sessionId) == entry) {
                log.info("回收空闲沙箱会话 {}（空闲超过 {} 分钟）", sessionId, idleTimeoutMinutes);
                closeQuietly(entry, sessionId);
            }
        });
    }

    /**
     * 应用关闭时全量清理，SandboxConfiguration 的 cleanupAllSandboxes 再兜底
     */
    @PreDestroy
    public void closeAll() {
        if (sessions.isEmpty()) {
            return;
        }
        log.info("应用关闭，清理全部 {} 个沙箱会话", sessions.size());
        sessions.forEach((sessionId, entry) -> closeQuietly(entry, sessionId));
        sessions.clear();
    }

    private void closeQuietly(SessionEntry entry, String sessionId) {
        for (var sandbox : new AutoCloseable[]{entry.base, entry.browser}) {
            try {
                sandbox.close();
            } catch (Exception e) {
                log.warn("关闭会话 {} 的沙箱失败：{}", sessionId, e.getMessage());
            }
        }
    }

    /**
     * 一个会话的两个沙箱实例 + 最近使用时间
     */
    private static class SessionEntry {
        final BaseSandbox base;
        final BrowserSandbox browser;
        volatile long lastUsedAt;

        SessionEntry(BaseSandbox base, BrowserSandbox browser) {
            this.base = base;
            this.browser = browser;
            this.lastUsedAt = System.currentTimeMillis();
        }
    }
}
