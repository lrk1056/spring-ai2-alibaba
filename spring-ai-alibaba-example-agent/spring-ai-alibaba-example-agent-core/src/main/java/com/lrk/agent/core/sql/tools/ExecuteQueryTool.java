package com.lrk.agent.core.sql.tools;

import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 执行只读 SQL 查询：最多返回 10 行，并把结果格式化成易读文本返回给模型。
 */
@Component
@Slf4j
public class ExecuteQueryTool {

    private static final int MAX_ROWS = 10;

    private final JdbcTemplate jdbcTemplate;

    public ExecuteQueryTool(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Tool(name = "execute_query", description = "执行一条只读 SELECT 查询语句，返回最多 10 行结果")
    public String executeQuery(@ToolParam(description = "只读 SELECT 查询语句") String sql) {
        log.info("[SQL] 执行查询：{}", sql);
        if (sql == null || sql.isBlank()) {
            return "执行失败：SQL 不能为空";
        }
        String trimmed = sql.trim();
        String lower = trimmed.toLowerCase();
        if (!lower.startsWith("select") && !lower.startsWith("with")) {
            return "执行失败：只允许执行 SELECT 查询";
        }
        if (lower.contains("insert") || lower.contains("update") || lower.contains("delete") || lower.contains("drop") || lower.contains("alter") || lower.contains("truncate")) {
            return "执行失败：SQL 包含写操作关键字，只允许只读查询";
        }
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(trimmed);
            log.info("[SQL] 查询完成，返回 {} 行", rows.size());
            if (rows.isEmpty()) {
                return "查询成功，但没有符合条件的数据";
            }
            StringJoiner joiner = new StringJoiner("\n");
            for (int i = 0; i < Math.min(rows.size(), MAX_ROWS); i++) {
                joiner.add("第" + (i + 1) + "行：" + rows.get(i));
            }
            if (rows.size() > MAX_ROWS) {
                joiner.add("... 共 " + rows.size() + " 行，仅展示前 " + MAX_ROWS + " 行");
            }
            return joiner.toString();
        } catch (Exception e) {
            log.error("[SQL] 查询执行失败：{}", e.getMessage(), e);
            return "执行失败：" + e.getMessage();
        }
    }
}
