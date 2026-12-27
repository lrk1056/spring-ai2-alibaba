package com.lrk.agent.auditor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程28 启动类：LLM Auditor（多 Agent 答案事实审校与修订）。
 */
@SpringBootApplication
public class AuditorApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuditorApplication.class, args);
    }
}
