package com.lrk.dto;

import java.util.List;

/**
 * 文生图结果：返回百炼生成的图片地址列表。
 */
public record ImageResult(
        /** 使用的模型 */
        String model,
        /** 图片 URL 列表（有效期有限，应及时保存） */
        List<String> images,
        /** 本次生成耗时（毫秒） */
        long latencyMs) {
}
