package com.lrk.service;

/**
 * 未配置 DashScope API Key 时抛出的业务异常，由控制器返回 503。
 */
public class RagKeyMissingException extends RuntimeException {

    public RagKeyMissingException(String message) {
        super(message);
    }
}
