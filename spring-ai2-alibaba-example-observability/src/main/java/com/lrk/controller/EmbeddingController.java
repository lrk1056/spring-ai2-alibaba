package com.lrk.controller;

import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;
import com.alibaba.cloud.ai.dashscope.spec.DashScopeModel;
import com.lrk.model.EmbeddingResult;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 向量化接口：默认 embed() 与通用 call(EmbeddingRequest) 两条路径，均会产生 EmbeddingModel 观测埋点。
 */
@RestController
@RequestMapping("/observability/embedding")
public class EmbeddingController {

    private final EmbeddingModel embeddingModel;
    private final Tracer tracer;

    public EmbeddingController(EmbeddingModel embeddingModel, Tracer tracer) {
        this.embeddingModel = embeddingModel;
        this.tracer = tracer;
    }

    /**
     * 简化路径：直接调用 EmbeddingModel.embed(text)，模型与维度由 starter 自动选择。
     *
     * @param text 待向量化的文本，未传时使用默认值
     * @return 向量维度、本次耗时与 traceId
     */
    @GetMapping
    public EmbeddingResult embedding(@RequestParam(defaultValue = "你好，世界") String text) {
        long start = System.currentTimeMillis();
        float[] embeddings = embeddingModel.embed(text);
        // 只回传向量维度与耗时，避免把上千维浮点数组直接返回给前端
        return new EmbeddingResult(embeddings.length, System.currentTimeMillis() - start, currentTraceId());
    }

    /**
     * 通用路径：通过 EmbeddingRequest 显式指定模型（text-embedding-v3）。
     * 用于演示自定义请求参数下的 EmbeddingModel 观测埋点，接口返回结构保持一致。
     *
     * @param text 待向量化的文本
     * @return 向量维度、本次耗时与 traceId
     */
    @GetMapping("/generic")
    public EmbeddingResult embeddingGenericOpts(@RequestParam(defaultValue = "你好，世界") String text) {
        long start = System.currentTimeMillis();
        float[] embeddings = embeddingModel.call(new EmbeddingRequest(
                        List.of(text),
                        DashScopeEmbeddingOptions.builder()
                                .model(DashScopeModel.EmbeddingModel.EMBEDDING_V3.getValue())
                                .build()))
                .getResult().getOutput();
        return new EmbeddingResult(embeddings.length, System.currentTimeMillis() - start, currentTraceId());
    }

    private String currentTraceId() {
        Span span = tracer.currentSpan();
        return span == null ? "" : span.context().traceId();
    }
}
