package com.lrk.dto;

/**
 * 单个示例文件的入库结果。
 *
 * @param file   文件名
 * @param type   文件类型（md / txt / pdf / docx）
 * @param bytes  原始字节数
 * @param chunks 切分后的片段数
 */
public record IngestFileView(String file, String type, long bytes, int chunks) {
}
