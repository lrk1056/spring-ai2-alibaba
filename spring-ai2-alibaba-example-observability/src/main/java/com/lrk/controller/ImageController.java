package com.lrk.controller;

import com.lrk.model.ImageResult;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文生图接口：返回可访问的图片 URL，避免后端把图片字节流写回响应，前端可直接预览。
 */
@RestController
@RequestMapping("/observability/image")
public class ImageController {

    private final ImageModel imageModel;
    private final Tracer tracer;

    public ImageController(ImageModel imageModel, Tracer tracer) {
        this.imageModel = imageModel;
        this.tracer = tracer;
    }

    /**
     * 文生图接口。
     * <p>
     * 图像生成是百炼异步任务，ImageModel.call 内部会轮询直到拿到结果，因此耗时较长；
     * 这里只取出生成结果的 URL 返回，由浏览器直接加载图片。
     *
     * @param prompt 图片描述提示词
     * @return 图片 URL、本次调用耗时与 traceId
     */
    @GetMapping("/generate")
    public ImageResult generate(@RequestParam(defaultValue = "生成一张苹果的图片") String prompt) {
        long start = System.currentTimeMillis();
        ImageResponse response = imageModel.call(new ImagePrompt(prompt));
        // 取第一张结果的访问地址（百炼返回的临时 URL，带有效期）
        String url = response.getResult().getOutput().getUrl();
        return new ImageResult(url, System.currentTimeMillis() - start, currentTraceId());
    }

    private String currentTraceId() {
        Span span = tracer.currentSpan();
        return span == null ? "" : span.context().traceId();
    }
}
