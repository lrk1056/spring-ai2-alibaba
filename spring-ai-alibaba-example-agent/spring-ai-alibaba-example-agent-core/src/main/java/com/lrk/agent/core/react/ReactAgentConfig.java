package com.lrk.agent.core.react;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.lrk.agent.core.react.tools.FileReadTool;
import com.lrk.agent.core.react.tools.FileWriteTool;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程23：ReactAgent 示例配置。
 * <p>
 * 组装「系统指令 + 文件读写工具 + 工具调用日志拦截器 + 内存记忆」。
 */
@Configuration
@Slf4j
public class ReactAgentConfig {

    @Bean
    public ReactAgent reactAgent(ChatModel chatModel, FileReadTool fileReadTool, FileWriteTool fileWriteTool) throws GraphStateException {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(fileReadTool, fileWriteTool)
                .build()
                .getToolCallbacks();

        log.info("初始化 ReactAgent，注册工具数量：{}", tools.length);
        return ReactAgent.builder()
                .name("reactAgent")
                .description("带文件读写工具与日志拦截器的 ReAct Agent")
                .instruction("""
                        你是一个中文智能助手，可以使用文件读写工具帮助用户完成任务。
                        工作要求：
                        1. 需要查看文件内容时，先调用 read_file 工具；需要保存内容时，调用 write_file 工具。
                        2. 只能读写沙箱目录内的文件。
                        3. 回答使用中文，简洁准确，并说明调用过哪些工具以及结果。
                        """)
                .model(chatModel)
                .tools(tools)
                .interceptors(new LogToolInterceptor()) // 工具调用日志拦截器
                .saver(new MemorySaver())   // 内存上下文记忆
                .enableLogging(true)    // 开启日志，方便调试
                .build();
    }
}
