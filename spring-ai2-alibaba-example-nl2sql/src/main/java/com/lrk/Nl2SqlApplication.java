package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程20：NL2SQL 完整链路示例。
 *
 * <p>启动后访问 http://localhost:8102/ 打开管理页面，或直接按 api.http 调用接口。</p>
 */
@SpringBootApplication
public class Nl2SqlApplication {

    public static void main(String[] args) {
        SpringApplication.run(Nl2SqlApplication.class, args);
    }
}
