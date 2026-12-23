package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程21：Spring AI 可观测性示例。
 * <p>
 * 合并演示两块内容：
 * 1. Spring AI 内置 Observation 埋点（chat / embedding / image / tool calling）通过 Brave 上报 Zipkin；
 * 2. 自定义 ObservationHandler 监听 ChatModelObservationContext 生命周期，并把事件记录供前端查看。
 */
@SpringBootApplication
public class ObservabilityApplication {

    public static void main(String[] args) {
        SpringApplication.run(ObservabilityApplication.class, args);
    }
}
