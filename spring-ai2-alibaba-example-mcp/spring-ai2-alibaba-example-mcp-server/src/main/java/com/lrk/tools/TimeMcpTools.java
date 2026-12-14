package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 时间 MCP 工具：演示无参工具 */
@Slf4j
@Component
public class TimeMcpTools {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @McpTool(name = "currentDateTime", description = "获取服务器当前日期时间（yyyy-MM-dd HH:mm:ss）", generateOutputSchema = true)
    public String currentDateTime() {
        String now = LocalDateTime.now().format(FORMATTER);
        log.info("MCP 工具 currentDateTime 被调用，返回 {}", now);
        return now;
    }
}
