package com.lrk.agent.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程23~26 启动类：一个进程内聚合 React / RAG / SQL / Skills 四个 Agent 示例。
 * <p>
 * 各示例接口分别以 /react、/rag、/sql、/skills 为前缀，互不干扰。
 */
@SpringBootApplication
public class CoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreApplication.class, args);
    }
}
