package com.lrk.dto;

import java.util.List;

/**
 * 多模态能力清单，供前端展示。
 */
public record MultimodalMeta(
        /** 后端是否已就绪 */
        boolean ready,
        /** 密钥是否缺失 */
        boolean keyMissing,
        /** 图像生成模型 */
        String imageModel,
        /** 语音合成模型 */
        String ttsModel,
        /** 语音识别模型 */
        String asrModel,
        /** 可选音色列表 */
        List<String> voices) {
}
