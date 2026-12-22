package com.lrk.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 课程19 的两类"未执行"统一转 HTTP 417 ProblemDetail，前端据此展示友好中文提示：
 * 1. 模型拒绝生成 SELECT（写操作/超出表结构），detail 为模型答复原话；
 * 2. 模型违规生成了引用不存在表/字段的 SQL，执行失败被兜底拦截——
 *    避免 H2 原始错误（如 Table "ORDERS" not found）以 500 直接抛给前端。
 */
@RestControllerAdvice
public class SqlGenerationExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(SqlGenerationExceptionHandler.class);

    @ExceptionHandler(SqlGenerationException.class)
    public ProblemDetail handle(SqlGenerationException ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.EXPECTATION_FAILED,
                ex.getMessage()
        );
    }

    /** 兜底：模型生成的 SELECT 引用了不存在的表/字段，JdbcTemplate 执行失败，转为 417 而不是 500 */
    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail handleExecution(DataAccessException ex) {
        log.warn("生成的 SQL 执行失败: {}", ex.getMostSpecificCause().getMessage());
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.EXPECTATION_FAILED,
                "生成的 SQL 引用了示例库中不存在的表或字段，已被安全拦截、未执行（示例库只有 Authors、Publishers、Books 三张表），请换一个符合表结构的问题。"
        );
    }
}
