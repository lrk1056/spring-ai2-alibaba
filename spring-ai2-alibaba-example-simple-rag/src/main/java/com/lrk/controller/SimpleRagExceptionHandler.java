package com.lrk.controller;

import com.lrk.dto.ApiError;
import com.lrk.service.RagKeyMissingException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;
import java.time.OffsetDateTime;

/**
 * 课程13 错误分层：参数错误 400，未配置 Key / Redis 不可用 503，文档解析失败 500。
 */
@RestControllerAdvice(assignableTypes = SimpleRagController.class)
public class SimpleRagExceptionHandler {

    @ExceptionHandler(RagKeyMissingException.class)
    public ResponseEntity<ApiError> handleKeyMissing(RagKeyMissingException ex,
                                                     HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleBadRequest(IllegalArgumentException ex,
                                                     HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiError> handleRedis(DataAccessException ex,
                                                HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE,
                "Redis 不可用，请确认 Redis Stack 已启动且 spring.data.redis.url 正确："
                        + rootMessage(ex),
                request);
    }

    @ExceptionHandler({IOException.class, IllegalStateException.class})
    public ResponseEntity<ApiError> handleDocument(Exception ex, HttpServletRequest request) {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, rootMessage(ex), request);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message,
                                           HttpServletRequest request) {
        ApiError body = new ApiError(
                OffsetDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
