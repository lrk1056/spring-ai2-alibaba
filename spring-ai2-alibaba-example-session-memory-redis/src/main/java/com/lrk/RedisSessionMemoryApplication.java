package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程5：集成 Redis 的会话记忆。
 *
 * <p>提示：运行前需要本机 Redis 已启动（默认 redis://localhost:6379），
 * 并设置环境变量 AI_DASHSCOPE_API_KEY。
 */
@SpringBootApplication
public class RedisSessionMemoryApplication {

    public static void main(String[] args) {
        SpringApplication.run(RedisSessionMemoryApplication.class, args);
    }
}
