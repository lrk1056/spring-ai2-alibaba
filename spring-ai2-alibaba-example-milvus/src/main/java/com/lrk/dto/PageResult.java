package com.lrk.dto;

import java.util.List;

/**
 * 分页结果。Milvus 的 query 不支持 ORDER BY，这里在应用侧按 createdAt 排序后分页。
 */
public record PageResult<T>(List<T> items, int total, int limit, int offset) {
}
