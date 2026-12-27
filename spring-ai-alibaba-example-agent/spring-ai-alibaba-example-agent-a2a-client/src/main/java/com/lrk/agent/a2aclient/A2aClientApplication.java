package com.lrk.agent.a2aclient;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程30 启动类：A2A 客户端示例（远程调用服务端暴露的 SaaAgent）。
 */
@SpringBootApplication
public class A2aClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(A2aClientApplication.class, args);
    }
}
