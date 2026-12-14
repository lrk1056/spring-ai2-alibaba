package com.lrk.resources;

import org.springframework.ai.mcp.annotation.McpResource;
import org.springframework.stereotype.Component;

/**
 * MCP 资源示例：与工具不同，资源是"可读取的数据"，由客户端主动 list/read，
 * 不会作为函数交给模型调用。
 */
@Component
public class AppInfoMcpResource {

    @McpResource(
            uri = "course://app-info",
            name = "app-info",
            title = "课程与工程信息",
            description = "返回当前 MCP Server 的名称、版本与已提供的能力清单",
            mimeType = "application/json")
    public String appInfo() {
        return """
                {
                  "server": "spring-ai2-alibaba-example-mcp-server",
                  "version": "1.0.0",
                  "protocol": "STREAMABLE",
                  "tools": ["getWeatherForecast", "queryOrder", "add", "subtract", "multiply", "divide", "currentDateTime"],
                  "resources": ["course://app-info"],
                  "prompts": ["weather-brief"]
                }
                """;
    }
}
