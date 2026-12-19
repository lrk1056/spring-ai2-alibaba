package com.lrk.dto;

import java.time.OffsetDateTime;

/**
 * 统一错误响应。
 */
public record ApiError(OffsetDateTime timestamp, int status, String error, String message, String path) {
}
