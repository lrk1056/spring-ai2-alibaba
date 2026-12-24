package com.lrk.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "正常",
                "鉴权模式", new String[] { "自定义 Header（token-1）", "API Key（X-API-Key）", "OAuth2 客户端凭证" });
    }
}
