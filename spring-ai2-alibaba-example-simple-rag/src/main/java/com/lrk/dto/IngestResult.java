package com.lrk.dto;

import java.util.List;

/**
 * 示例文档批量入库结果。
 *
 * @param message     结果说明
 * @param totalFiles  文件数
 * @param totalChunks 片段总数
 * @param files       各文件明细
 * @param latencyMs   解析、向量化、写入总耗时
 */
public record IngestResult(String message, int totalFiles, int totalChunks, List<IngestFileView> files, long latencyMs) {
}
