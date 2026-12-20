package com.lrk.service;

import com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeImageProperties;
import com.lrk.dto.ImageRequest;
import com.lrk.dto.ImageResult;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImageGeneration;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImageOptionsBuilder;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 文生图服务：调用百炼图像模型生成图片。
 * <p>
 * DashScopeImageModel 内部完成“提交任务 + 轮询结果”，对使用者是同步调用。
 * 默认模型与轮询超时在 application.yaml 的 spring.ai.dashscope.image 下配置。
 */
@Service
public class ImageService {

    private final ImageModel imageModel;
    private final DashScopeImageProperties imageProperties;

    public ImageService(ImageModel imageModel, DashScopeImageProperties imageProperties) {
        this.imageModel = imageModel;
        this.imageProperties = imageProperties;
    }

    /**
     * 根据描述生成图片。
     *
     * @param request 画面描述与可选尺寸
     * @return 图片 URL 列表
     */
    public ImageResult generate(ImageRequest request) {
        long start = System.currentTimeMillis();

        ImageOptionsBuilder options = ImageOptionsBuilder.builder().width(request.getWidth()).height(request.getHeight());
        ImageResponse response = imageModel.call(new ImagePrompt(request.getPrompt(), options.build()));

        List<String> images = response.getResults().stream().map(ImageGeneration::getOutput).map(Image::getUrl).toList();
        return new ImageResult(imageProperties.getModel(), images, System.currentTimeMillis() - start);
    }
}
