package com.lrk.agent.core.sql.tools;

import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 查询指定表的字段结构（列名、类型、是否可空）。
 */
@Component
@Slf4j
public class GetSchemaTool {

    private final JdbcTemplate jdbcTemplate;

    public GetSchemaTool(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Tool(name = "get_schema", description = "查询指定表的字段结构（列名、类型、是否可空），用于编写正确的 SQL")
    public String getSchema(@ToolParam(description = "表名") String tableName) {
        if (tableName == null || tableName.isBlank()) {
            return "表名不能为空";
        }
        String safeName = tableName.trim().toLowerCase();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT column_name, data_type, is_nullable FROM information_schema.columns "
                        + "WHERE UPPER(table_schema) = 'PUBLIC' AND LOWER(table_name) = LOWER(?) ORDER BY ordinal_position",
                safeName);
        log.info("[SQL] 查询表 {} 的字段结构，共 {} 列", safeName, rows.size());
        if (rows.isEmpty()) {
            return "表不存在或没有字段：" + safeName;
        }
        return rows.stream()
                .map(row -> row.get("COLUMN_NAME") + " " + row.get("DATA_TYPE")
                        + ("YES".equalsIgnoreCase(String.valueOf(row.get("IS_NULLABLE"))) ? " (可空)" : " (非空)"))
                .collect(Collectors.joining("\n"));
    }
}
