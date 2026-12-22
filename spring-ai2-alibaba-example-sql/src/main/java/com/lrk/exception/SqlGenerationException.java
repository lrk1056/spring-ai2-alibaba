package com.lrk.exception;

/** 模型没有生成可执行的 SELECT（写操作或不支持的问题）时抛出，message 原样带给调用方 */
public class SqlGenerationException extends RuntimeException {

    public SqlGenerationException(String response) {
        super(response);
    }
}
