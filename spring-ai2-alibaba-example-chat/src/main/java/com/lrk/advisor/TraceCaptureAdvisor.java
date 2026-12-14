package com.lrk.advisor;

import cn.hutool.core.util.StrUtil;
import com.lrk.trace.ChatTrace;
import com.lrk.utils.ChatResponseUtil;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 课程1：把 SimpleLoggerAdvisor 打到控制台的请求 / 响应，抓成结构化对象供前端展示。
 * <p>
 * 日志给人看，快照给页面看。同步与流式都支持，流式会累计每个分片并在完成时给出完整响应。
 *
 * <p>order 取 `LOWEST_PRECEDENCE - 1`，位于其他 Advisor 之后、终端 ChatModelCallAdvisor 之前：
 * 终端 Advisor 固定占用 LOWEST_PRECEDENCE，若这里也取该值，排序后会落到终端之后而永远不会执行。
 * 处于最内层意味着拿到的是其他 Advisor 处理后的最终请求，以及模型返回的原始 ChatResponse。
 */
public class TraceCaptureAdvisor implements CallAdvisor, StreamAdvisor {

    private final StringBuilder content = new StringBuilder();  // 响应内容
    private final AtomicInteger chunks = new AtomicInteger();  // 分片数

    private volatile ChatTrace.Request requestView; // 请求元信息
    private volatile ChatResponse lastResponse; // 最后一个响应
    private volatile long elapsedMs; // 耗时
    private long startNanos = System.nanoTime();

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        startNanos = System.nanoTime();
        requestView = toView(request.prompt(), false);
        ChatClientResponse response = chain.nextCall(request);
        elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        accept(response.chatResponse(), true);
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        startNanos = System.nanoTime();
        requestView = toView(request.prompt(), true);
        return chain.nextStream(request)
                .doOnNext(response -> accept(response.chatResponse(), false))   // 每个分片
                .doOnComplete(() -> elapsedMs = (System.nanoTime() - startNanos) / 1_000_000);  // 完成时累计耗时
    }

    /**
     * 在调用完成后读取；流式需等 Flux 完成，否则只能拿到已到达的分片
     */
    public ChatTrace snapshot() {
        ChatResponse response = lastResponse;
        var metadata = Optional.ofNullable(response).map(ChatResponse::getMetadata);
        // metadata 可能为空（例如模型调用失败或分片缺少元数据），先包成 Optional 再逐层取值，避免 NPE
        String model = Optional.ofNullable(requestView)
                .map(ChatTrace.Request::model)
                .or(() -> metadata.map(m -> m.getModel()))
                .orElse(null);
        ChatTrace.Usage usage = metadata.map(m -> m.getUsage())
                .map(u -> new ChatTrace.Usage(u.getPromptTokens(), u.getCompletionTokens(), u.getTotalTokens()))
                .orElse(null);
        String finishReason = Optional.ofNullable(response)
                .map(ChatResponse::getResult)
                .map(g -> g.getMetadata())
                .map(m -> m.getFinishReason())
                .orElse(null);

        long elapsed = elapsedMs > 0 ? elapsedMs : (System.nanoTime() - startNanos) / 1_000_000;
        return new ChatTrace(requestView, new ChatTrace.Response(content.toString(), model, finishReason, usage, elapsed, chunks.get()));
    }

    /**
     * 累加响应内容
     */
    private void accept(ChatResponse response, boolean replace) {
        if (response == null) {
            return;
        }
        lastResponse = response;
        // 工具调用等分片没有文本，textOf 统一返回空串，这里只处理有内容的分片
        String text = ChatResponseUtil.textOf(response);
        if (StrUtil.isEmpty(text)) {
            return;
        }
        if (replace) {
            content.setLength(0);
        }
        content.append(text);
        chunks.incrementAndGet();
    }

    /**
     * 从 Prompt 抽取请求元信息
     */
    private static ChatTrace.Request toView(Prompt prompt, boolean stream) {
        // Prompt 未显式设置 options 时为 null，用 Optional 读取，避免整条 trace 因缺省配置失败
        var options = Optional.ofNullable(prompt.getOptions());
        List<ChatTrace.Message> messages = Optional.ofNullable(prompt.getInstructions())
                .orElse(List.of())
                .stream()
                .map(message -> new ChatTrace.Message(message.getMessageType().getValue(), message.getText()))
                .toList();
        return new ChatTrace.Request(
                options.map(ChatOptions::getModel).orElse(null),
                options.map(ChatOptions::getTemperature).orElse(null),
                options.map(ChatOptions::getMaxTokens).orElse(null),
                stream,
                messages);
    }

    @Override
    public String getName() {
        return "trace-capture-advisor";
    }

    @Override
    public int getOrder() {
        // 不能直接用 LOWEST_PRECEDENCE：终端 ChatModelCallAdvisor 占用该值，同值时本 Advisor 会被排在它之后而不执行
        return Ordered.LOWEST_PRECEDENCE - 1;
    }
}
