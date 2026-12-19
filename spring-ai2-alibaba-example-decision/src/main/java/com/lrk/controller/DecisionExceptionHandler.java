package com.lrk.controller;

import com.lrk.dto.ApiError;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

/**
 * 把配置缺失、参数错误和上游调用失败转换成前端可读的错误。
 */
@Slf4j
@RestControllerAdvice
public class DecisionExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError badRequest(IllegalArgumentException exception) {
        return new ApiError("bad_request", exception.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ApiError notReady(IllegalStateException exception) {
        return new ApiError("not_ready", exception.getMessage());
    }

    @ExceptionHandler(RestClientResponseException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public ApiError upstreamError(RestClientResponseException exception) {
        log.warn("decision-model 调用失败: status={}, body={}", exception.getStatusCode(), abbreviate(exception.getResponseBodyAsString()));
        return new ApiError("upstream_error", "百炼决策模型调用失败（HTTP " + exception.getStatusCode().value() + "），请检查 API Key、Workspace URL 和模型权限");
    }

    @ExceptionHandler(ResourceAccessException.class)
    @ResponseStatus(HttpStatus.GATEWAY_TIMEOUT)
    public ApiError timeout(ResourceAccessException exception) {
        log.warn("decision-model 网络异常: {}", exception.getMessage());
        return new ApiError("upstream_timeout", "连接百炼决策模型超时，请检查网络或稍后重试");
    }

    private static String abbreviate(String text) {
        if (text == null || text.length() <= 500) {
            return text;
        }
        return text.substring(0, 500) + "...";
    }
}
