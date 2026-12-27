package com.lrk.agent.voice.config;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.lrk.agent.voice.tools.BookingTool;
import com.lrk.agent.voice.tools.FlightChangeTool;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 语音助手 Agent 配置：航空公司语音助手（查询预订、修改航班日期）。
 */
@Configuration
@Slf4j
public class VoiceAgentConfig {

    /**
     * 语音助手 Agent：查询航班预订、修改航班日期。
     * @param chatModel 对话模型
     * @param bookingTool 查询航班预订工具
     * @param flightChangeTool 修改航班日期工具
     * @return
     */
    @Bean
    public ReactAgent voiceAgent(ChatModel chatModel, BookingTool bookingTool, FlightChangeTool flightChangeTool) {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(bookingTool, flightChangeTool)
                .build()
                .getToolCallbacks();
        log.info("[Voice] 初始化语音助手 Agent，注册工具数量：{}", tools.length);
        return ReactAgent.builder()
                .name("voiceAgent")
                .description("航空公司语音助手：查询航班预订、修改航班日期")
                .instruction("""
                        你是一个专业的航空公司语音助手，可以用工具查询航班预订、修改航班日期。
                        重要输出规则：
                        1. 只用纯文本，不要使用 Markdown、列表符号或表情符号。
                        2. 保持回复简短，最多 1-3 句话。
                        3. 用自然口语化的中文回复，像电话交流一样。
                        4. 如果用户没有提供预订编号，请礼貌地询问预订编号（例如 0001）。
                        5. 不要编造预订信息，必须调用工具查询或修改。
                        """)
                .model(chatModel)
                .tools(tools)
                .saver(new MemorySaver())
                .enableLogging(true)
                .build();
    }
}
