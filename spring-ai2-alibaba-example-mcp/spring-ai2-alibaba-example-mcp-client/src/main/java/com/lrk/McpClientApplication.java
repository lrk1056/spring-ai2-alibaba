package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程8工程3启动类：本地 MCP Client。
 *
 * <p>Server（课程8工程2，端口 8088）未启动时本应用也必须能正常启动，
 * 关键是 application.yaml 中的 {@code spring.ai.mcp.client.initialized: false}（惰性连接）。
 */
@SpringBootApplication
public class McpClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(McpClientApplication.class, args);
    }
}
