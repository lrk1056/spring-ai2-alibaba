package com.lrk.observation;

import com.lrk.model.ObservationEvent;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存版观测事件存储：只保留最近 100 条，供前端轮询展示自定义 Handler 的 onStart / onStop。
 * 演示用，生产环境应替换为日志、指标或持久化存储。
 */
@Component
public class ObservationEventStore {

    private static final int MAX_EVENTS = 100;

    // 并发链接队列：记录观测事件列表
    private final ConcurrentLinkedDeque<ObservationEvent> events = new ConcurrentLinkedDeque<>();

    private final AtomicLong sequence = new AtomicLong();

    /**
     * 记录一条 START 事件，返回事件 ID 供后续 STOP / ERROR 关联。
     */
    public long appendStart(String traceId, String operationName, String contextualName, String detail) {
        long id = sequence.incrementAndGet();
        push(new ObservationEvent(id, traceId, operationName, contextualName, "开始", System.currentTimeMillis(), null, detail));
        return id;
    }

    /**
     * 记录一条 STOP 事件，携带从 START 到 STOP 的耗时。
     */
    public void appendStop(long id, String traceId, String operationName, String contextualName, long durationMs, String detail) {
        push(new ObservationEvent(id, traceId, operationName, contextualName, "结束", System.currentTimeMillis(), durationMs, detail));
    }

    /**
     * 记录一条 ERROR 事件，detail 为异常信息。
     */
    public void appendError(long id, String traceId, String operationName, String contextualName, String detail) {
        push(new ObservationEvent(id, traceId, operationName, contextualName, "异常", System.currentTimeMillis(), null, detail));
    }

    /**
     * 取最近 limit 条事件（按时间正序）。ConcurrentLinkedDeque 保证并发读写安全。
     */
    public List<ObservationEvent> recent(int limit) {
        List<ObservationEvent> snapshot = new ArrayList<>(events);
        int from = Math.max(0, snapshot.size() - Math.max(1, limit));
        return new ArrayList<>(snapshot.subList(from, snapshot.size()));
    }

    private void push(ObservationEvent event) {
        events.addLast(event);
        while (events.size() > MAX_EVENTS) {
            events.pollFirst();
        }
    }
}
