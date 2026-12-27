package com.lrk.agent.core.sql.tools;

import lombok.extern.slf4j.Slf4j;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * SQL 安全校验：只允许只读的 SELECT 查询，禁止写操作与多语句。
 */
@Component
@Slf4j
public class QueryCheckerTool {

    /** 写操作或危险关键字，命中即拒绝执行 */
    private static final Pattern FORBIDDEN = Pattern.compile(
            "\\b(insert|update|delete|drop|alter|truncate|create|replace|merge|grant|revoke|call|exec)\\b",
            Pattern.CASE_INSENSITIVE);

    @Tool(name = "check_sql", description = "校验待执行的 SQL 是否为安全的只读查询语句，返回校验结果")
    public String checkSql(@ToolParam(description = "待校验的 SQL 语句") String sql) {
        log.info("[SQL] 校验 SQL：{}", sql);
        if (sql == null || sql.isBlank()) {
            return "校验不通过：SQL 不能为空";
        }
        String trimmed = sql.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("select") && !lower.startsWith("with")) {
            return "校验不通过：只允许执行 SELECT 查询语句";
        }
        if (FORBIDDEN.matcher(trimmed).find()) {
            return "校验不通过：SQL 包含写操作或危险关键字，只允许只读查询";
        }
        if (trimmed.contains(";") && !trimmed.endsWith(";")) {
            return "校验不通过：不允许一次执行多条 SQL 语句";
        }
        return "校验通过：可以执行该只读查询";
    }
}
