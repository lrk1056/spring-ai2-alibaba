package com.lrk.agent.graph;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程27 启动类：StateGraph 图结构可视化（Mermaid / PlantUML 导出）与 Spring AI Alibaba Studio 集成。
 */
@SpringBootApplication
@Slf4j
public class GraphApplication {

    public static void main(String[] args) {
        SpringApplication.run(GraphApplication.class, args);
        log.info("[Graph] 课程27 启动完成：http://localhost:8107/graph/list ，Studio 调试台：http://localhost:8107/chatui");
    }
}
