package com.lrk.observation;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.log4j.Log4j;
import lombok.extern.log4j.Log4j2;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.content.Content;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 自定义 ObservationHandler：只关注聊天模型调用（ChatModelObservationContext）。
 * <p>
 * 模型调用开始时（onStart）追加一个低基数标签并记录“开始”事件；
 * 模型调用结束时（onStop）计算并记录耗时，写入“结束”事件；
 * 模型调用异常时（onError）记录“异常”事件。
 * <p>
 * 事件同时输出到控制台日志并写入 {@link ObservationEventStore}，前端通过接口轮询展示。
 * 声明为 {@code @Component} 后，由 Spring Boot 的 Observation 自动配置统一注册到全局 ObservationRegistry，
 * 无需手工注册（手工重复注册会导致每个事件被记录两遍）。
 */
@Log4j2
@Component
public class CustomerObservationHandler implements ObservationHandler<ChatModelObservationContext> {

    private final ObservationEventStore eventStore;

    private final Tracer tracer;

    /** 观测上下文实例 -> “开始”事件 ID，结束时用同一个 ID 关联 */
    private final Map<Observation.Context, Long> startEventIds = new ConcurrentHashMap<>();

    /** 观测上下文实例 -> 开始时间戳（毫秒），用于计算耗时 */
    private final Map<Observation.Context, Long> startTimes = new ConcurrentHashMap<>();

    /** 记录“开始”时的 traceId，避免 onStop / onError 时当前 Span 已出栈导致取不到 */
    private final Map<Observation.Context, String> traceIds = new ConcurrentHashMap<>();

    public CustomerObservationHandler(ObservationEventStore eventStore, Tracer tracer) {
        this.eventStore = eventStore;
        this.tracer = tracer;
    }

    /**
     * 模型调用开始时触发：补充低基数标签，并记录一条“开始”事件。
     * 此时当前 Span 尚未出栈，可以取到所属 traceId。
     */
    @Override
    public void onStart(ChatModelObservationContext context) {

        String message = context.getRequest().getInstructions().stream()
                .map(Content::getText)
                .collect(Collectors.joining("\n"));
        // 高基数标签：把用户提示词放入 "gen_ai.prompt" 标签中
        context.addHighCardinalityKeyValue(KeyValue.of("gen_ai.prompt", message));

        // 低基数标签：值取值范围有限，可安全地作为指标维度（区别于可能包含 prompt 的高基数标签）
        context.addLowCardinalityKeyValue(KeyValue.of("测试低基数Key", "测试低基数Value"));

        String traceId = currentTraceId();
        String operationName = operationName(context);
        long eventId = eventStore.appendStart(traceId, operationName, context.getContextualName(), formatKeyValues(context));
        startEventIds.put(context, eventId);
        startTimes.put(context, System.currentTimeMillis());
        traceIds.put(context, traceId);
        log.info("[自定义观测处理器] 开始 -> {}", formatKeyValues(context));
    }

    /**
     * 模型调用结束时触发（包括部分异常场景）：根据“开始”时的记录计算耗时并写入“结束”事件。
     */
    @Override
    public void onStop(ChatModelObservationContext context) {
        long now = System.currentTimeMillis();
        Long startTime = startTimes.remove(context);
        Long eventId = startEventIds.remove(context);
        String traceId = traceIds.remove(context);
        long durationMs = startTime == null ? 0 : now - startTime;
        if (eventId != null) {
            eventStore.appendStop(eventId, traceId == null ? currentTraceId() : traceId, operationName(context), context.getContextualName(), durationMs, formatKeyValues(context));
        }
        log.info("[自定义观测处理器] 结束（耗时 {} 毫秒） -> {}", durationMs, formatKeyValues(context));
    }

    /**
     * 模型调用抛出异常时触发：清理开始记录并写入“异常”事件，错误信息来自上下文。
     */
    @Override
    public void onError(ChatModelObservationContext context) {
        Long eventId = startEventIds.remove(context);
        startTimes.remove(context);
        String traceId = traceIds.remove(context);
        String error = context.getError() == null ? "未知异常" : context.getError().getMessage();
        if (eventId != null) {
            eventStore.appendError(eventId, traceId == null ? currentTraceId() : traceId, operationName(context), context.getContextualName(), error);
        }
        log.error("[自定义观测处理器] 异常 -> {}", error);
    }

    /**
     * 只接管聊天模型调用的上下文，其他观测（向量、图片、HTTP 等）不处理。
     */
    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ChatModelObservationContext;
    }

    /** 观测操作名：优先使用上下文名称，缺失时退回上下文描述名 */
    private String operationName(ChatModelObservationContext context) {
        return context.getName() != null ? context.getName() : context.getContextualName();
    }

    /** 获取当前线程 Span 的 traceId；没有当前 Span 时返回空字符串 */
    private String currentTraceId() {
        Span span = tracer.currentSpan();
        return span == null ? "" : span.context().traceId();
    }

    /** 把低基数标签格式化为 "key=value, key=value" 形式，用于日志与事件详情 */
    private String formatKeyValues(Observation.Context context) {
        return context.getLowCardinalityKeyValues().stream().map(kv -> kv.getKey() + "=" + kv.getValue()).collect(Collectors.joining(", "));
    }
}
