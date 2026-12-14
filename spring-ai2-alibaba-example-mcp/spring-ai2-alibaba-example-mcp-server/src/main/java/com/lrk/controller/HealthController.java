package com.lrk.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 存活探针：便于 MCP Client 或前端在调用工具前判断服务是否就绪 */
@RestController
public class HealthController {

    /** GET /mcp/health，返回固定 JSON：{"status":"UP","server":"mcp-server"} */
    @GetMapping("/mcp/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "server", "mcp-server");
    }
}
