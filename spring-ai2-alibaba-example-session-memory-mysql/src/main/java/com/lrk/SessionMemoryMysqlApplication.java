package com.lrk;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程6启动类：集成 MySQL 的会话记忆。
 * <p>
 * {@code @MapperScan} 扫描 mapper 包，把 {@link com.lrk.mapper.SessionMapper} 注册为 Spring Bean；
 * SessionService / JdbcSessionRepository 由 session-jdbc starter 自动装配，无需在此声明。
 */
@SpringBootApplication
@MapperScan("com.lrk.mapper")
public class SessionMemoryMysqlApplication {

    public static void main(String[] args) {
        SpringApplication.run(SessionMemoryMysqlApplication.class, args);
    }
}
