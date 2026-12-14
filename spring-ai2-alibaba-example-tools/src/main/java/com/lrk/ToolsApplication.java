package com.lrk;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程7启动类：工具调用示例。
 * MapperScan 指定 Mapper 接口所在包，OrderMapper 才能被注入到 OrderTools。
 */
@MapperScan("com.lrk.mapper")
@SpringBootApplication
public class ToolsApplication {

    public static void main(String[] args) {
        SpringApplication.run(ToolsApplication.class, args);
    }
}
