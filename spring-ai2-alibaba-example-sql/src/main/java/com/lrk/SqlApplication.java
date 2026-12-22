package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 课程19启动类：自然语言生成 SQL（NL2SQL），并在 H2 内存库中执行 */
@SpringBootApplication
public class SqlApplication {
    public static void main(String[] args) {
        SpringApplication.run(SqlApplication.class, args);
    }
}
