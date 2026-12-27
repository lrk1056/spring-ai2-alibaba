package com.lrk.agent.core.sql.tools;

import lombok.extern.slf4j.Slf4j;
import java.util.List;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 列出数据库中所有可用表。
 */
@Component
@Slf4j
public class ListTablesTool {

    private final JdbcTemplate jdbcTemplate;

    public ListTablesTool(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Tool(name = "list_tables", description = "列出数据库中的所有业务表名，用于了解可以查询哪些表")
    public String listTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE UPPER(table_schema) = 'PUBLIC' ORDER BY table_name",
                String.class);
        log.info("[SQL] 查询数据表清单，共 {} 张表：{}", tables.size(), tables);
        return tables.isEmpty() ? "数据库中没有表" : String.join(", ", tables);
    }
}
