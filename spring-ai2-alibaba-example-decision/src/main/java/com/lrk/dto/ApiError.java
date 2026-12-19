package com.lrk.dto;

/**
 * 统一错误响应。
 *
 * @param error   错误类型
 * @param message 可展示给前端的说明
 */
public record ApiError(String error, String message) {
}
