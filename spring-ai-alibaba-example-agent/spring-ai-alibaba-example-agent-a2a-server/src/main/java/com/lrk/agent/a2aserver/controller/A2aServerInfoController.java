package com.lrk.agent.a2aserver.controller;

import lombok.extern.slf4j.Slf4j;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程30：A2A 服务端信息接口（供前端展示 AgentCard 地址与调用方式）。
 */
@RestController
@RequestMapping("/a2a-server")
@Slf4j
public class A2aServerInfoController {

    @Value("${spring.ai.alibaba.a2a.server.card.name:SaaAgent}")
    private String agentName;

    @Value("${spring.ai.alibaba.a2a.server.card.url:http://127.0.0.1:8110/a2a}")
    private String agentUrl;

    @Value("${server.port:8110}")
    private String port;

    @GetMapping("/info")
    public Map<String, Object> info() {
        log.info("[A2A-Server] 返回服务信息，agentName={}，agentUrl={}", agentName, agentUrl);
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("agentName", agentName);
        info.put("agentUrl", agentUrl);
        info.put("wellKnownUrl", "http://127.0.0.1:" + port + "/.well-known/agent.json");
        info.put("protocol", "A2A / JSONRPC");
        info.put("hint", "请先启动本服务（8110），再启动 A2A 客户端（8111）进行远程调用");
        return info;
    }
}
