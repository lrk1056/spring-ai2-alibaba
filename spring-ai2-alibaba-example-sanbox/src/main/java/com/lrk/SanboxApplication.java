package com.lrk;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程17：沙箱工具示例应用。
 *
 * 复刻自官方示例 sandbox-simple-tool，演示如何把 Docker 沙箱能力接入 Agent 工具链：
 * <ul>
 *   <li>SandboxService：基于 Docker 的沙箱容器管理器（预热容器池）</li>
 *   <li>BaseSandbox：Python / Shell 代码执行沙箱</li>
 *   <li>BrowserSandbox：浏览器自动化沙箱（导航、快照）</li>
 *   <li>ToolkitInit：把上述沙箱能力包装成 ToolCallback 交给 ReactAgent</li>
 *   <li>自定义工具：CalculatorTool 四则运算、WeatherTool 模拟天气</li>
 * </ul>
 *
 * 运行前提：本机 Docker 可用（unix:///var/run/docker.sock），首次启动会拉取沙箱镜像。
 */
@Slf4j
@SpringBootApplication
public class SanboxApplication {

    public static void main(String[] args) {
        SpringApplication.run(SanboxApplication.class, args);
        log.info("\n=========================================================\n"
                + "  课程17 · 沙箱工具 示例启动完成\n"
                + "  健康检查:  GET  http://localhost:8099/sanbox/health\n"
                + "  工具列表:  GET  http://localhost:8099/sanbox/tools\n"
                + "  发送消息:  POST http://localhost:8099/sanbox/chat\n"
                + "  重置会话:  DELETE http://localhost:8099/sanbox/reset\n"
                + "  可用工具: 计算器(四则运算) / 天气(模拟) / Python / Shell / 浏览器导航\n"
                + "=========================================================");
    }
}
